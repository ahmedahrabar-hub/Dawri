package ma.dawri.exception;

/**
 * Levée quand un guichet appelle le suivant alors qu'aucun ticket
 * n'attend dans ses services. Situation métier normale, pas un bug.
 * Cas particulier de ressource introuvable : traduite en 404.
 */
public class EmptyQueueException extends ResourceNotFoundException {

    public EmptyQueueException(int numeroGuichet) {
        super("Aucun ticket en attente pour le guichet " + numeroGuichet);
    }
}
