package ma.dawri.service;

import ma.dawri.dto.CounterResponse;

/**
 * Gestion de l'état d'un guichet par l'agent : ouvrir, mettre en pause, fermer.
 */
public interface CounterService {

    /** Ouvre le guichet : il peut ensuite appeler des tickets. */
    CounterResponse open(Long counterId);

    /** Pause temporaire : refusée si un ticket est en cours au guichet. */
    CounterResponse pause(Long counterId);

    /** Fermeture : refusée si un ticket est en cours au guichet. */
    CounterResponse close(Long counterId);
}
