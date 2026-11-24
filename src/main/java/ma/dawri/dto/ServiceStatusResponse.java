package ma.dawri.dto;

/**
 * Un service de l'agence tel que le citoyen le voit avant de prendre un ticket.
 *
 * @param waiting              personnes en attente maintenant
 * @param openCounters         guichets ouverts pour ce service
 * @param estimatedWaitSeconds attente d'un ticket pris maintenant (null si aucun guichet ouvert)
 */
public record ServiceStatusResponse(
        Long id,
        String name,
        String prefix,
        int waiting,
        long openCounters,
        Integer estimatedWaitSeconds,
        String estimatedWaitLabel
) {
}
