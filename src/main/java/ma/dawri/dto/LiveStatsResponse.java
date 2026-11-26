package ma.dawri.dto;

import java.util.List;

/**
 * Chiffres en direct d'une agence pour la journée, envoyés au tableau de bord du responsable
 * (/topic/branch/{id}/stats) à chaque changement. Les durées sont des moyennes en secondes, null sans données.
 *
 * @param avgWaitSeconds    attente réelle moyenne des tickets appelés aujourd'hui (appel − prise)
 * @param avgServiceSeconds durée moyenne d'un passage servi aujourd'hui (servi − appel)
 */
public record LiveStatsResponse(
        Long branchId,
        long waiting,
        long called,
        long servedToday,
        long noShowToday,
        long cancelledToday,
        long openCounters,
        Integer avgWaitSeconds,
        Integer avgServiceSeconds,
        List<ServiceLive> services
) {
    /** Les mêmes chiffres pour un service. */
    public record ServiceLive(Long serviceTypeId, String name, long waiting, long servedToday) {
    }
}
