package ma.dawri.mapper;

import ma.dawri.dto.TicketResponse;
import ma.dawri.entity.Ticket;
import org.springframework.stereotype.Component;

/**
 * Convertit les entités Ticket en DTO renvoyés par l'API.
 * Doit être appelé dans une transaction (accès aux relations LAZY).
 */
@Component
public class TicketMapper {

    
    public TicketResponse toResponse(Ticket ticket, Integer position) {
        Integer counterNumber = ticket.getCounter() != null
                ? ticket.getCounter().getNumber()
                : null;

        return new TicketResponse(
                ticket.getNumber(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getSource(),
                ticket.getServiceType().getName(),
                ticket.getAccessToken(),
                position,
                ticket.getEstimatedWaitSeconds(),
                counterNumber,
                ticket.getCreatedAt(),
                ticket.getCalledAt()
        );
    }
}