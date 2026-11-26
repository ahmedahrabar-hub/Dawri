package ma.dawri.event;

/**
 * Publié quand un guichet change d'état (ouvert, en pause, fermé) :
 * le nombre de guichets ouverts change, donc l'attente estimée aussi.
 */
public record CounterEvent(Long counterId) {
}
