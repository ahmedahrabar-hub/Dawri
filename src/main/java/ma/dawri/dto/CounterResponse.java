package ma.dawri.dto;

import ma.dawri.entity.CounterStatus;

import java.util.List;

/**
 * État d'un guichet, renvoyé à l'agent après ouverture, pause ou fermeture.
 *
 * @param services noms des services traités par ce guichet
 */
public record CounterResponse(
        Long id,
        int number,
        CounterStatus status,
        List<String> services
) {
}
