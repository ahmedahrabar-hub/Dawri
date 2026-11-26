package ma.dawri.entity;

/**
 * Catégorie de l'usager : les prioritaires (personnes âgées, femmes enceintes,
 * personnes handicapées, rendez-vous) passent avant les tickets normaux.
 */
public enum Priority {

    NORMAL(0),
    PRIORITAIRE(1);

    private final int poids;

    Priority(int poids) {
        this.poids = poids;
    }

    public int getPoids() {
        return poids;
    }
}