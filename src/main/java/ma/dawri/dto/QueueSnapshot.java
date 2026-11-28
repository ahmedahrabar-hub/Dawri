package ma.dawri.dto;

import java.util.List;

/**
 * État de la file d'un service. Le canal public reçoit les indicateurs et une liste vide.
 *
 * @param openCounters    nombre de guichets ouverts pour ce service
 * @param nextWaitSeconds attente d'un ticket qui serait pris maintenant (null si aucun guichet ouvert)
 * @param waiting         tickets en attente, dans l'ordre d'appel (sans jeton d'accès)
 */
public record QueueSnapshot(
        Long serviceTypeId,
        String serviceName,
        int waitingCount,
        long openCounters,
        Integer nextWaitSeconds,
        List<AgentTicketResponse> waiting
) {
    public QueueSnapshot sansTickets() {
        return new QueueSnapshot(serviceTypeId, serviceName, waitingCount, openCounters, nextWaitSeconds, List.of());
    }
}
