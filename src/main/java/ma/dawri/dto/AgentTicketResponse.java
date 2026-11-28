package ma.dawri.dto;

import ma.dawri.entity.Priority;
import ma.dawri.entity.TicketSource;
import ma.dawri.entity.TicketStatus;

import java.time.Instant;

/**
 * Ticket vu par l'agent de guichet.
 * Ne contient JAMAIS le jeton d'accès du citoyen (moindre privilège).
 *
 * @param id        identifiant utilisé par l'agent pour servir, marquer absent ou rappeler
 * @param queueRank rang dans la file (ordre d'appel, vieillissement compris) : permet de fusionner plusieurs files
 */
public record AgentTicketResponse(
        Long id,
        String number,
        TicketStatus status,
        Priority priority,
        TicketSource source,
        String serviceName,
        Integer counterNumber,
        Instant createdAt,
        Instant calledAt,
        Instant queueRank,
        Long serviceTypeId
) {
}
