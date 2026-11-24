package ma.dawri.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Levée quand un guichet appelle le suivant alors qu'aucun ticket
 * n'attend dans ses services. Situation métier normale, pas un bug.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class EmptyQueueException extends RuntimeException {

    public EmptyQueueException(int numeroGuichet) {
        super("Aucun ticket en attente pour le guichet " + numeroGuichet);
    }
}
