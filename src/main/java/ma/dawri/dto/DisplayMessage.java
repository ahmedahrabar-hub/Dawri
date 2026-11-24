package ma.dawri.dto;

import java.time.Instant;

/**
 * Message envoyé à l'écran de la salle d'attente quand un ticket est appelé.
 * Volontairement minimal : aucun nom, téléphone ni jeton (écran public).
 *
 * @param rappel true si c'est un nouvel appel du même ticket
 */
public record DisplayMessage(
        String number,
        Integer counterNumber,
        String serviceName,
        Instant calledAt,
        boolean rappel
) {
}
