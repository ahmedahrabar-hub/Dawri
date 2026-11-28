package ma.dawri.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Format unique des erreurs renvoyées par l'API.
 * Jamais de trace Java : seulement ce qui est utile au client.
 *
 * @param fieldErrors erreurs de validation par champ (absent du JSON s'il n'y en a pas)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors,
        String code
) {
}
