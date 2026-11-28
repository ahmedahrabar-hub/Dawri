package ma.dawri.dto;

import java.util.List;

/**
 * État complet de la file d'un service, envoyé à chaque changement
 * (aux agents, et à la page d'accueil du citoyen qui affiche l'attente du moment).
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
}
