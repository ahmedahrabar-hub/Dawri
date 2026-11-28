package ma.dawri.service;

import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CounterResponse;

import java.util.List;
import java.util.Optional;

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

    /** Guichets d'une agence, par numéro (pour que l'agent choisisse le sien). */
    List<CounterResponse> listByBranch(Long branchId);

    /** Le ticket actuellement appelé à ce guichet, s'il y en a un. */
    Optional<AgentTicketResponse> currentTicket(Long counterId);
}
