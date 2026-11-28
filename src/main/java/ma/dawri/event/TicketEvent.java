package ma.dawri.event;

/**
 * Événement publié par le service à chaque changement d'un ticket.
 * Il ne transporte que l'identifiant : l'écouteur relit l'état à jour en base APRÈS le commit.
 *
 * @param ancienServiceTypeId service d'origine en cas de transfert (sa file change aussi), sinon null
 */
public record TicketEvent(Long ticketId, Type type, Long ancienServiceTypeId) {

    public enum Type { CREATED, CALLED, RECALLED, SERVED, NO_SHOW, CANCELLED, TRANSFERRED, EXPIRED, RATED }

    public static TicketEvent of(Long ticketId, Type type) {
        return new TicketEvent(ticketId, type, null);
    }
}
