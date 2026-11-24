package ma.dawri.event;

/**
 * « Votre tour approche » : publié une seule fois par ticket, quand il ne reste plus que
 * {@link #SEUIL} personnes ou moins devant lui. Point de contact avec la partie d'Adnan :
 * son écouteur enverra la notification push au téléphone du citoyen.
 *
 * @param position nombre de personnes devant le citoyen au moment de l'événement
 */
public record TurnApproachingEvent(Long ticketId, int position) {

    public static final int SEUIL = 3;
}
