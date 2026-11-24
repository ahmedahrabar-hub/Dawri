package ma.dawri.dto;

import java.util.List;

/**
 * État complet de la file d'un service, envoyé aux agents à chaque changement.
 *
 * @param openCounters nombre de guichets ouverts pour ce service
 * @param waiting      tickets en attente, dans l'ordre d'appel (sans jeton d'accès)
 */
public record QueueSnapshot(
        Long serviceTypeId,
        String serviceName,
        int waitingCount,
        long openCounters,
        List<AgentTicketResponse> waiting
) {
}
