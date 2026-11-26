package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.dto.DisplayMessage;
import ma.dawri.dto.QueueSnapshot;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketStatus;
import ma.dawri.event.TicketEvent;
import ma.dawri.event.TicketEvent.Type;
import ma.dawri.mapper.TicketMapper;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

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
    private final TicketMapper ticketMapper;
    private final SimpMessagingTemplate messaging;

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
            messaging.convertAndSend("/topic/branch/" + agenceId + "/display", new DisplayMessage(
                    ticket.getNumber(),
                    ticket.getCounter() != null ? ticket.getCounter().getNumber() : null,
                    service.getName(),
                    ticket.getCalledAt(),
                    event.type() == Type.RECALLED));
        }

        // 2. Le citoyen concerné, si son ticket a quitté la file (appelé, servi, absent, annulé)
        if (ticket.getStatus() != TicketStatus.WAITING) {
            messaging.convertAndSend("/topic/ticket/" + ticket.getAccessToken(),
                    ticketMapper.toResponse(ticket, null));
        }

        // 3. La file du service (et l'ancienne file en cas de transfert)
        diffuserFile(service);
        if (event.ancienServiceTypeId() != null) {
            serviceTypeRepository.findById(event.ancienServiceTypeId()).ifPresent(this::diffuserFile);
        }
    }

    /**
     * Une seule requête, dans l'ordre d'appel : l'indice de chaque ticket est sa position.
     * On prévient les agents (file complète) puis chaque citoyen en attente (sa nouvelle position).
     */
    private void diffuserFile(ServiceType service) {
        List<Ticket> enAttente = ticketRepository
                .findByServiceTypeIdAndStatusOrderByPriorityWeightDescCreatedAtAsc(service.getId(), TicketStatus.WAITING);

        messaging.convertAndSend("/topic/service/" + service.getId() + "/queue", new QueueSnapshot(
                service.getId(),
                service.getName(),
                enAttente.size(),
                enAttente.stream().map(ticketMapper::toAgentResponse).toList()));

        for (int position = 0; position < enAttente.size(); position++) {
            Ticket t = enAttente.get(position);
            messaging.convertAndSend("/topic/ticket/" + t.getAccessToken(), ticketMapper.toResponse(t, position));
        }
    }
}
