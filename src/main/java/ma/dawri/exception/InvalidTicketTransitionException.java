package ma.dawri.exception;

import ma.dawri.entity.TicketStatus;

/**
 * Transition interdite par la machine à états du ticket
 * (ex. servir un ticket annulé, annuler un ticket déjà appelé).
 * Cas particulier de règle métier : traduite en 409 Conflict.
 */
public class InvalidTicketTransitionException extends BusinessRuleException {

    public InvalidTicketTransitionException(String action, String numeroTicket, TicketStatus statutActuel) {
        super("Action « " + action + " » impossible : le ticket " + numeroTicket
                + " est " + statutActuel);
    }
}
