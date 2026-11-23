package ma.dawri.entity;

/**
 * État d'un guichet.
 */
public enum CounterStatus {

    OPEN,     // ouvert : l'agent sert les usagers
    PAUSED,   // en pause temporaire
    CLOSED;   // fermé

    /**
     * Seul un guichet ouvert peut appeler le ticket suivant.
     * Il est aussi le seul compté dans l'estimation du temps d'attente.
     */
    public boolean peutAppeler() {
        return this == OPEN;
    }
}