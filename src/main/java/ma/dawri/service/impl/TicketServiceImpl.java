package ma.dawri.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketSource;
import ma.dawri.entity.TicketStatus;
import ma.dawri.exception.EmptyQueueException;
import ma.dawri.mapper.TicketMapper;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.service.TicketService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;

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

    /** false en développement pour pouvoir tester en dehors des horaires d'ouverture. */
    @Value("${dawri.controle-horaires:true}")
    private boolean controleHoraires;

    @Override
    @Transactional
    public TicketResponse create(CreateTicketRequest request) {
        // 1. Verrouiller le service : les numérotations de ce service passent une par une
        ServiceType service = serviceTypeRepository.findByIdForUpdate(request.serviceTypeId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Service introuvable"));

        // 2. Règles métier : service actif, agence active et ouverte
        verifierPriseDeTicketPossible(service);

        // 3. Numéro du jour : A001, A002...
        LocalDate aujourdHui = LocalDate.now(FUSEAU);
        long dejaPris = ticketRepository.countByServiceTypeIdAndTicketDate(service.getId(), aujourdHui);
        String numero = String.format("%s%03d", service.getPrefix(), dejaPris + 1);

        // 4 et 5. Créer et enregistrer le ticket
        Ticket ticket = new Ticket(numero, service, request.priorityOuNormal(),
                TicketSource.EN_LIGNE, request.phone(), genererJeton());
        ticketRepository.save(ticket);

        log.info("Ticket {} créé pour le service « {} »", numero, service.getName());

        // 6. Réponse avec la position dans la file
        return ticketMapper.toResponse(ticket, calculerPosition(ticket));
    }

    @Override
    @Transactional(readOnly = true)
    public TicketResponse getByToken(String accessToken) {
        Ticket ticket = trouverParJeton(accessToken);
        return ticketMapper.toResponse(ticket, calculerPosition(ticket));
    }

    @Override
    @Transactional
    public TicketResponse cancel(String accessToken) {
        Ticket ticket = trouverParJeton(accessToken);
        try {
            ticket.cancel();   // la règle WAITING → CANCELLED est dans l'entité
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        log.info("Ticket {} annulé", ticket.getNumber());
        return ticketMapper.toResponse(ticket, null);
    }

    // ---------------- Agent ----------------

    @Override
    @Transactional
    public AgentTicketResponse callNext(Long counterId) {
        // 1. Verrouiller le guichet : un double-clic du même agent passe en deux temps
        Counter counter = counterRepository.findByIdForUpdate(counterId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Guichet introuvable"));

        // 2. Règles métier : guichet ouvert, et ticket précédent terminé
        if (!counter.getStatus().peutAppeler()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le guichet " + counter.getNumber() + " n'est pas ouvert (" + counter.getStatus() + ")");
        }
        if (ticketRepository.existsByCounterIdAndStatus(counterId, TicketStatus.CALLED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le guichet " + counter.getNumber()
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

        log.info("Ticket {} appelé au guichet {}", ticket.getNumber(), counter.getNumber());
        return ticketMapper.toAgentResponse(ticket);
    }

    // ---------------- Méthodes privées ----------------

    private void verifierPriseDeTicketPossible(ServiceType service) {
        Branch agence = service.getBranch();
        if (!service.isActive() || !agence.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce service n'est pas disponible");
        }
        if (controleHoraires && !agence.estOuverteA(LocalTime.now(FUSEAU))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "L'agence est fermée (horaires : " + agence.getOpeningTime()
                            + " - " + agence.getClosingTime() + ")");
        }
    }

    private Ticket trouverParJeton(String accessToken) {
        return ticketRepository.findByAccessToken(accessToken)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ticket introuvable"));
    }

    /** Personnes devant ce ticket, ou null s'il n'est plus en attente. */
    private Integer calculerPosition(Ticket ticket) {
        if (ticket.getStatus() != TicketStatus.WAITING) {
            return null;
        }
        long devant = ticketRepository.countAhead(
                ticket.getServiceType().getId(),
                ticket.getPriorityWeight(),
                ticket.getCreatedAt(),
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