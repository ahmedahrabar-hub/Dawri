package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.dto.QueueSnapshot;
import ma.dawri.dto.WaitEstimate;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketStatus;
import ma.dawri.event.CounterEvent;
import ma.dawri.event.TicketEvent;
import ma.dawri.event.TurnApproachingEvent;
import ma.dawri.event.TicketEvent.Type;
import ma.dawri.mapper.TicketMapper;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Diffuse en temps réel (WebSocket/STOMP) chaque changement de ticket.
 *
 * Point clé : la diffusion a lieu APRÈS le commit (AFTER_COMMIT).
 * Si la transaction échoue (rollback), aucun message ne part : l'écran n'affiche jamais
 * un appel qui n'a pas réellement eu lieu en base.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueueBroadcastService {

    private final TicketRepository ticketRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final CounterRepository counterRepository;
    private final TicketMapper ticketMapper;
    private final WaitTimeService waitTimeService;
    private final SimpMessagingTemplate messaging;
    private final ApplicationEventPublisher events;
    private final LiveStatsService liveStatsService;

    /** Tickets déjà prévenus que leur tour approche (en mémoire : au pire, un doublon après un redémarrage). */
    private final Set<Long> alertesEnvoyees = ConcurrentHashMap.newKeySet();

    /**
     * La transaction d'origine est terminée : on en ouvre une nouvelle, en lecture seule,
     * pour relire l'état réellement enregistré.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onTicketEvent(TicketEvent event) {
        try {
            diffuser(event);
        } catch (Exception e) {
            // Le ticket est déjà enregistré : une panne de diffusion ne doit pas faire échouer la requête
            log.warn("Diffusion temps réel impossible pour le ticket {} ({})", event.ticketId(), event.type(), e);
        }
    }

    private void diffuser(TicketEvent event) {
        Ticket ticket = ticketRepository.findById(event.ticketId()).orElse(null);
        if (ticket == null) {
            return;
        }
        ServiceType service = ticket.getServiceType();

        // 1. Écran de la salle : « A007 → guichet 2 »
        if (event.type() == Type.CALLED || event.type() == Type.RECALLED) {
            Long agenceId = service.getBranch().getId();
            messaging.convertAndSend("/topic/branch/" + agenceId + "/display",
                    ticketMapper.toDisplay(ticket, event.type() == Type.RECALLED));
        }

        // 2. Le citoyen concerné, si son ticket a quitté la file (appelé, servi, absent, annulé)
        if (ticket.getStatus() != TicketStatus.WAITING) {
            messaging.convertAndSend("/topic/ticket/" + ticket.getAccessToken(),
                    ticketMapper.toResponse(ticket, null, null));
        }
        if (event.type() == Type.RATED) return;

        // 3. La file du service (et l'ancienne file en cas de transfert)
        diffuserFile(service);
        if (event.ancienServiceTypeId() != null) {
            serviceTypeRepository.findById(event.ancienServiceTypeId()).ifPresent(this::diffuserFile);
        }

        // 4. Les chiffres en direct du tableau de bord du responsable
        diffuserStats(service.getBranch().getId());
    }

    private void diffuserStats(Long branchId) {
        messaging.convertAndSend("/topic/branch/" + branchId + "/stats", liveStatsService.calculer(branchId));
    }

    /**
     * Un guichet a été ouvert, mis en pause ou fermé : le nombre de guichets ouverts change,
     * donc l'attente estimée de TOUS les citoyens des services de ce guichet change aussi.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onCounterEvent(CounterEvent event) {
        try {
            counterRepository.findById(event.counterId())
                    .ifPresent(guichet -> {
                        guichet.getServices().forEach(this::diffuserFile);
                        event.anciensServices().stream()
                                .filter(id -> guichet.getServices().stream().noneMatch(s -> s.getId().equals(id)))
                                .forEach(id -> serviceTypeRepository.findById(id).ifPresent(this::diffuserFile));
                        diffuserStats(guichet.getBranch().getId());
                    });
        } catch (Exception e) {
            log.warn("Diffusion temps réel impossible pour le guichet {}", event.counterId(), e);
        }
    }

    /**
     * Une seule requête, dans l'ordre d'appel : l'indice de chaque ticket est sa position.
     * On prévient les agents (file complète) puis chaque citoyen en attente (position + attente estimée).
     */
    private void diffuserFile(ServiceType service) {
        List<Ticket> enAttente = ticketRepository
                .findByServiceTypeIdAndStatusOrderByQueueRankAscIdAsc(service.getId(), TicketStatus.WAITING);
        // Une position de plus que la file : la dernière estimation est celle d'un ticket pris maintenant
        List<WaitEstimate> estimations = waitTimeService.estimerFile(service, enAttente.size() + 1);

        var instantane = construireInstantane(service, enAttente, estimations);
        messaging.convertAndSend("/topic/service/" + service.getId() + "/queue", instantane.sansTickets());
        messaging.convertAndSend("/topic/agent/service/" + service.getId() + "/queue", instantane);

        for (int position = 0; position < enAttente.size(); position++) {
            Ticket t = enAttente.get(position);
            messaging.convertAndSend("/topic/ticket/" + t.getAccessToken(),
                    ticketMapper.toResponse(t, position, estimations.get(position)));

            // « Votre tour approche » : une seule fois par ticket (la notification push est la partie d'Adnan)
            if (position <= TurnApproachingEvent.SEUIL && alertesEnvoyees.add(t.getId())) {
                events.publishEvent(new TurnApproachingEvent(t.getId(), position));
            }
        }
    }

    /**
     * L'état actuel d'une file, au même format que les messages diffusés :
     * la page de l'agent le charge à l'ouverture, puis reçoit les mises à jour en direct.
     */
    @Transactional(readOnly = true)
    public QueueSnapshot instantane(Long serviceTypeId) {
        ServiceType service = serviceTypeRepository.findById(serviceTypeId)
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable"));
        List<Ticket> enAttente = ticketRepository
                .findByServiceTypeIdAndStatusOrderByQueueRankAscIdAsc(serviceTypeId, TicketStatus.WAITING);
        return construireInstantane(service, enAttente, waitTimeService.estimerFile(service, enAttente.size() + 1));
    }

    private QueueSnapshot construireInstantane(ServiceType service, List<Ticket> enAttente,
                                               List<WaitEstimate> estimations) {
        return new QueueSnapshot(
                service.getId(),
                service.getName(),
                enAttente.size(),
                waitTimeService.guichetsOuverts(service.getId()),
                estimations.get(enAttente.size()).seconds(),
                enAttente.stream().map(ticketMapper::toAgentResponse).toList());
    }
}
