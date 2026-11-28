package ma.dawri.mapper;

import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.DisplayMessage;
import ma.dawri.dto.TicketResponse;
import ma.dawri.dto.WaitEstimate;
import ma.dawri.entity.Ticket;
import org.springframework.stereotype.Component;

/**
 * Convertit les entités Ticket en DTO renvoyés par l'API.
 * Doit être appelé dans une transaction (accès aux relations LAZY).
 */
@Component
public class TicketMapper {

    /**
     * Ticket vu par le citoyen (contient son jeton d'accès).
     *
     * @param position   nombre de personnes devant (null si le ticket n'est plus en attente)
     * @param estimation attente estimée maintenant (null si le ticket n'est plus en attente)
     */
    public TicketResponse toResponse(Ticket ticket, Integer position, WaitEstimate estimation) {
        return new TicketResponse(
                ticket.getNumber(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getSource(),
                ticket.getServiceType().getName(),
                ticket.getServiceType().getBranch().getName(),
                ticket.getAccessToken(),
                position,
                estimation != null ? estimation.seconds() : null,
                estimation != null ? estimation.label() : null,
                numeroGuichet(ticket),
                ticket.getCreatedAt(),
                ticket.getCalledAt(),
                ticket.getRating()
        );
    }

    /** Ticket vu par l'agent : sans jeton d'accès. */
    public AgentTicketResponse toAgentResponse(Ticket ticket) {
        return new AgentTicketResponse(
                ticket.getId(),
                ticket.getNumber(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getSource(),
                ticket.getServiceType().getName(),
                numeroGuichet(ticket),
                ticket.getCreatedAt(),
                ticket.getCalledAt(),
                ticket.getQueueRank(),
                ticket.getServiceType().getId()
        );
    }

    /** Appel tel qu'affiché sur l'écran de la salle : aucune donnée personnelle. */
    public DisplayMessage toDisplay(Ticket ticket, boolean rappel) {
        return new DisplayMessage(
                ticket.getNumber(),
                numeroGuichet(ticket),
                ticket.getServiceType().getName(),
                ticket.getCalledAt(),
                rappel);
    }

    /** Numéro du guichet qui a appelé le ticket, ou null s'il n'a pas encore été appelé. */
    private Integer numeroGuichet(Ticket ticket) {
        return ticket.getCounter() != null ? ticket.getCounter().getNumber() : null;
    }
}
