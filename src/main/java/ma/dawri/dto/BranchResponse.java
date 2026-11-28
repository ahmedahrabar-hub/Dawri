package ma.dawri.dto;

import java.time.LocalTime;
import java.util.List;

/**
 * Page d'accueil du citoyen : l'agence, ses horaires et ses services avec leur attente.
 *
 * @param openNow l'agence est-elle ouverte à l'heure actuelle (heure du Maroc) ?
 */
public record BranchResponse(
        Long id,
        String name,
        String organizationName,
        String address,
        LocalTime openingTime,
        LocalTime closingTime,
        boolean openNow,
        boolean closedToday,
        List<ServiceStatusResponse> services
) {
}
