package ma.dawri.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CounterTicketResponse;
import ma.dawri.dto.CreateCounterTicketRequest;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.dto.TransferRequest;
import ma.dawri.dto.WaitEstimate;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Agent;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Counter;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketSource;
import ma.dawri.entity.TicketStatus;
import ma.dawri.event.TicketEvent;
import ma.dawri.event.TicketEvent.Type;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.EmptyQueueException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.mapper.TicketMapper;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.security.QrSigningService;
import ma.dawri.service.TicketService;
import ma.dawri.service.ActionLogService;
import ma.dawri.service.ClosureService;
import ma.dawri.service.WaitTimeService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

/**
 * Logique métier des tickets.
 * Le service ne parle jamais de HTTP : il lève des exceptions métier
 * (ResourceNotFoundException, BusinessRuleException...) que GlobalExceptionHandler traduit en codes HTTP.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TicketRepository ticketRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final CounterRepository counterRepository;
    private final TicketMapper ticketMapper;
    private final WaitTimeService waitTimeService;
    private final QrSigningService qrSigningService;
    private final ActionLogService journal;
    private final ClosureService closures;
    private final Clock clock;

    /** Publie un TicketEvent ; QueueBroadcastService le diffuse en temps réel après le commit. */
    private final ApplicationEventPublisher events;

    /** false en développement pour pouvoir tester en dehors des horaires d'ouverture. */
    @Value("${dawri.controle-horaires:true}")
    private boolean controleHoraires;

    /** Anti-abus : tickets actifs maximum pour un même numéro de téléphone. */
    @Value("${dawri.tickets-actifs-par-telephone:2}")
    private int ticketsActifsParTelephone;

    // ---------------- Citoyen ----------------

    @Override
    @Transactional
    public TicketResponse create(CreateTicketRequest request) {
        return creer(request, null);
    }

    @Override
    @Transactional
    public CounterTicketResponse createAuGuichet(CreateCounterTicketRequest request, ComptePersonnel agent) {
        var ticket = creer(new CreateTicketRequest(request.serviceTypeId(), request.priority(), null), agent);
        return new CounterTicketResponse(ticket.number(), ticket.serviceName(), ticket.priority(), ticket.source());
    }

    private TicketResponse creer(CreateTicketRequest request, ComptePersonnel agent) {
        // 1. Verrouiller le service : les numérotations de ce service passent une par une
        ServiceType service = serviceTypeRepository.findByIdForUpdate(request.serviceTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable"));

        // 2. Règles métier : service actif, agence active et ouverte
        ZonedDateTime maintenant = clock.instant().atZone(FUSEAU);
        verifierPriseDeTicketPossible(service, maintenant);

        // 3. Numéro du jour : A001, A002... (les tickets transférés gardent leur numéro : on les compte aussi)
        LocalDate aujourdHui = maintenant.toLocalDate();
        long dejaPris = ticketRepository.countNumerosDistribues(
                service.getBranch().getId(), service.getPrefix(), aujourdHui);
        String numero = String.format("%s%03d", service.getPrefix(), dejaPris + 1);

        // 4. Canal : « sur place » seulement avec la signature du QR code de CETTE agence
        TicketSource source = agent == null ? TicketSource.EN_LIGNE : TicketSource.GUICHET;
        if (request.qr() != null && !request.qr().isBlank()) {
            if (!qrSigningService.verifier(service.getBranch().getId(), request.qr())) {
                throw new BusinessRuleException("QR code invalide pour cette agence : scannez celui affiché à l'entrée");
            }
            source = TicketSource.QR_CODE;
        }

        // 5. Anti-abus : un même téléphone ne garde pas plus de N tickets actifs (en attente ou appelés)
        if (source.depuisTelephone() && request.phone() != null) {
            long actifs = ticketRepository.countByPhoneAndStatusIn(request.phone(),
                    List.of(TicketStatus.WAITING, TicketStatus.CALLED));
            if (actifs >= ticketsActifsParTelephone) {
                throw new BusinessRuleException("Ce numéro a déjà " + actifs
                        + " tickets en cours : utilisez ou annulez l'un d'eux avant d'en prendre un autre");
            }
        }

        // 6. Créer et enregistrer le ticket
        Ticket ticket = new Ticket(numero, service, request.priorityOuNormal(),
                source, request.phone(), genererJeton());
        ticketRepository.save(ticket);
        if (agent != null) {
            journal.enregistrer(agent, ActionType.CREATION, "TICKET", ticket.getId(), service.getBranch().getId(), "Source GUICHET");
        }

        // 7. Position et attente estimée. L'estimation initiale est ENREGISTRÉE sur le ticket :
        //    comparée plus tard à l'attente réelle (calledAt − createdAt), elle prouve la fiabilité de l'estimation.
        Integer position = calculerPosition(ticket);
        WaitEstimate estimation = waitTimeService.estimer(service, position);
        ticket.setEstimatedWaitSeconds(estimation.seconds());   // dirty checking : UPDATE au commit

        log.info("Ticket {} créé pour le service « {} » (position {}, {})",
                numero, service.getName(), position, estimation.label());
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.CREATED));

        return ticketMapper.toResponse(ticket, position, estimation);
    }

    @Override
    @Transactional(readOnly = true)
    public TicketResponse getByToken(String accessToken) {
        Ticket ticket = trouverParJeton(accessToken);
        Integer position = calculerPosition(ticket);
        WaitEstimate estimation = position != null ? waitTimeService.estimer(ticket.getServiceType(), position) : null;
        return ticketMapper.toResponse(ticket, position, estimation);
    }

    @Override
    @Transactional
    public TicketResponse cancel(String accessToken) {
        Ticket ticket = trouverParJeton(accessToken);
        ticket.cancel();   // la règle WAITING → CANCELLED est dans l'entité
        log.info("Ticket {} annulé", ticket.getNumber());
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.CANCELLED));
        return ticketMapper.toResponse(ticket, null, null);
    }

    @Override
    @Transactional
    public TicketResponse rate(String accessToken, int rating) {
        Ticket ticket = ticketRepository.findByAccessTokenForUpdate(accessToken)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket introuvable"));
        ticket.noter(rating);
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.RATED));
        return ticketMapper.toResponse(ticket, null, null);
    }

    // ---------------- Agent ----------------

    @Override
    @Transactional
    public AgentTicketResponse callNext(Long counterId) {
        // 1. Verrouiller le guichet : un double-clic du même agent passe en deux temps
        Counter counter = counterRepository.findByIdForUpdate(counterId)
                .orElseThrow(() -> new ResourceNotFoundException("Guichet introuvable"));

        // 2. Règles métier : guichet ouvert, et ticket précédent terminé
        if (!counter.getStatus().peutAppeler()) {
            throw new BusinessRuleException(
                    "Le guichet " + counter.getNumber() + " n'est pas ouvert (" + counter.getStatus() + ")");
        }
        if (ticketRepository.existsByCounterIdAndStatus(counterId, TicketStatus.CALLED)) {
            throw new BusinessRuleException("Le guichet " + counter.getNumber()
                    + " a déjà un ticket appelé : terminez-le avant d'appeler le suivant");
        }

        // 3. Services traités par ce guichet
        List<Long> serviceIds = counter.getServices().stream()
                .map(ServiceType::getId)
                .toList();
        if (serviceIds.isEmpty()) {
            throw new EmptyQueueException(counter.getNumber());
        }

        // 4. Prochain ticket : FOR UPDATE SKIP LOCKED, un autre agent ne peut pas le prendre
        Ticket ticket = ticketRepository.findNextWaitingForUpdate(serviceIds)
                .orElseThrow(() -> new EmptyQueueException(counter.getNumber()));

        // 5. Transition WAITING → CALLED (règle dans l'entité).
        //    Pas besoin de save() : Hibernate enregistre la modification au commit (dirty checking).
        ticket.call(counter);
        journal.enregistrerCourant(ActionType.APPEL, "TICKET", ticket.getId(),
                ticket.getServiceType().getBranch().getId(), "Guichet " + counterId);

        log.info("Ticket {} appelé au guichet {}", ticket.getNumber(), counter.getNumber());
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.CALLED));
        return ticketMapper.toAgentResponse(ticket);
    }

    @Override
    @Transactional
    public AgentTicketResponse serve(Long ticketId) {
        return serve(ticketId, null);
    }

    @Override
    @Transactional
    public AgentTicketResponse serve(Long ticketId, Agent agent) {
        Ticket ticket = trouverPourAgent(ticketId);
        ticket.serve(agent);   // CALLED → SERVED

        // La durée réelle du passage fait évoluer la moyenne du service (EWMA, valeurs aberrantes ignorées)
        Long duree = ticket.dureeServiceSecondes();
        if (duree != null) {
            ticket.getServiceType().updateAverage(duree);
        }

        log.info("Ticket {} servi en {} s", ticket.getNumber(), duree);
        journal.enregistrerCourant(ActionType.SERVI, "TICKET", ticket.getId(),
                ticket.getServiceType().getBranch().getId(), null);
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.SERVED));
        return ticketMapper.toAgentResponse(ticket);
    }

    @Override
    @Transactional
    public AgentTicketResponse markNoShow(Long ticketId) {
        Ticket ticket = trouverPourAgent(ticketId);
        ticket.markNoShow();   // CALLED → NO_SHOW (ne compte pas dans la durée moyenne)
        journal.enregistrerCourant(ActionType.ABSENT, "TICKET", ticket.getId(),
                ticket.getServiceType().getBranch().getId(), null);
        log.info("Ticket {} marqué absent", ticket.getNumber());
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.NO_SHOW));
        return ticketMapper.toAgentResponse(ticket);
    }

    @Override
    @Transactional
    public AgentTicketResponse recall(Long ticketId) {
        Ticket ticket = trouverPourAgent(ticketId);
        ticket.recall();   // reste CALLED, calledAt remis à maintenant
        journal.enregistrerCourant(ActionType.RAPPEL, "TICKET", ticket.getId(),
                ticket.getServiceType().getBranch().getId(), null);
        log.info("Ticket {} rappelé", ticket.getNumber());
        events.publishEvent(TicketEvent.of(ticket.getId(), Type.RECALLED));
        return ticketMapper.toAgentResponse(ticket);
    }

    @Override
    @Transactional
    public AgentTicketResponse transfer(Long ticketId, TransferRequest request) {
        Ticket ticket = trouverPourAgent(ticketId);
        ServiceType destination = serviceTypeRepository.findById(request.serviceTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Service de destination introuvable"));

        ServiceType actuel = ticket.getServiceType();
        if (Objects.equals(actuel.getId(), destination.getId())) {
            throw new BusinessRuleException("Le ticket " + ticket.getNumber() + " est déjà dans ce service");
        }
        if (!Objects.equals(actuel.getBranch().getId(), destination.getBranch().getId())) {
            throw new BusinessRuleException("Transfert impossible vers un service d'une autre agence");
        }
        if (!destination.isActive()) {
            throw new BusinessRuleException("Le service « " + destination.getName() + " » n'est pas disponible");
        }

        ticket.transferTo(destination);   // → WAITING dans le nouveau service, createdAt conservé
        journal.enregistrerCourant(ActionType.TRANSFERT, "TICKET", ticket.getId(), destination.getBranch().getId(),
                "Service " + actuel.getId() + " vers " + destination.getId());
        log.info("Ticket {} transféré de « {} » vers « {} »",
                ticket.getNumber(), actuel.getName(), destination.getName());
        events.publishEvent(new TicketEvent(ticket.getId(), Type.TRANSFERRED, actuel.getId()));
        return ticketMapper.toAgentResponse(ticket);
    }

    // ---------------- Tâches planifiées ----------------

    @Override
    @Transactional
    public int marquerAbsencesAutomatiques(Instant limite) {
        int absents = 0;
        for (Ticket candidat : ticketRepository.findByStatusAndCalledAtBefore(TicketStatus.CALLED, limite)) {
            // On reverrouille et on revérifie : l'agent a pu servir ou rappeler entre-temps
            Ticket ticket = ticketRepository.findByIdForUpdate(candidat.getId()).orElse(null);
            if (ticket == null || ticket.getStatus() != TicketStatus.CALLED || !ticket.getCalledAt().isBefore(limite)) {
                continue;
            }
            ticket.markNoShow();
            events.publishEvent(TicketEvent.of(ticket.getId(), Type.NO_SHOW));
            log.info("Ticket {} marqué absent automatiquement (appelé à {}, sans réponse)",
                    ticket.getNumber(), ticket.getCalledAt());
            absents++;
        }
        return absents;
    }

    @Override
    @Transactional
    public int cloturerJournee(Long branchId, LocalDate jusquAu) {
        int expires = 0;
        for (Ticket candidat : ticketRepository.findByServiceTypeBranchIdAndStatusAndTicketDateLessThanEqual(
                branchId, TicketStatus.WAITING, jusquAu)) {
            Ticket ticket = ticketRepository.findByIdForUpdate(candidat.getId()).orElse(null);
            if (ticket == null || ticket.getStatus() != TicketStatus.WAITING) {
                continue;   // appelé pendant la clôture : on le laisse suivre son cours
            }
            ticket.expire();
            events.publishEvent(TicketEvent.of(ticket.getId(), Type.EXPIRED));
            expires++;
        }
        if (expires > 0) {
            log.info("Clôture de l'agence {} jusqu'au {} : {} ticket(s) expiré(s)", branchId, jusquAu, expires);
        }
        return expires;
    }

    // ---------------- Méthodes privées ----------------

    private void verifierPriseDeTicketPossible(ServiceType service, ZonedDateTime maintenant) {
        Branch agence = service.getBranch();
        if (!service.isActive() || !agence.isActive()) {
            throw new BusinessRuleException("Ce service n'est pas disponible");
        }
        closures.verifierJourOuvert(agence.getId(), maintenant.toLocalDate());
        if (controleHoraires && !agence.estOuverteA(maintenant.toLocalTime())) {
            throw new BusinessRuleException("L'agence est fermée (horaires : " + agence.getOpeningTime()
                    + " - " + agence.getClosingTime() + ")");
        }
    }

    private Ticket trouverParJeton(String accessToken) {
        return ticketRepository.findByAccessToken(accessToken)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket introuvable"));
    }

    /** Charge le ticket en le verrouillant : deux actions de l'agent sur le même ticket passent l'une après l'autre. */
    private Ticket trouverPourAgent(Long ticketId) {
        return ticketRepository.findByIdForUpdate(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket introuvable"));
    }

    /** Personnes devant ce ticket, ou null s'il n'est plus en attente. */
    private Integer calculerPosition(Ticket ticket) {
        if (ticket.getStatus() != TicketStatus.WAITING) {
            return null;
        }
        long devant = ticketRepository.countAhead(
                ticket.getServiceType().getId(),
                ticket.getQueueRank(),
                ticket.getId(),
                TicketStatus.WAITING);
        return (int) devant;
    }

    /** Jeton secret de 43 caractères, impossible à deviner. */
    private String genererJeton() {
        byte[] octets = new byte[32];
        RANDOM.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }
}
