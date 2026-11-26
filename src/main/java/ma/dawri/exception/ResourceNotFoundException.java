package ma.dawri.exception;

/**
 * Ressource demandée inexistante (ticket, guichet, service...).
 * Traduite en 404 par GlobalExceptionHandler.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
