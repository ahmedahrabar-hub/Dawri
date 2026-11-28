package ma.dawri.exception;

/**
 * Action refusée par une règle métier (guichet fermé, agence fermée, ticket déjà en cours...).
 * La requête est valide, mais l'état actuel ne permet pas l'action.
 * Traduite en 409 Conflict par GlobalExceptionHandler.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
