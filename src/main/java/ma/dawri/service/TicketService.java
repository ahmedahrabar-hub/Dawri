package ma.dawri.service;

import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CounterTicketResponse;
import ma.dawri.dto.CreateCounterTicketRequest;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.dto.TransferRequest;
import ma.dawri.entity.Agent;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Opérations sur les tickets : celles du citoyen (prendre, consulter, annuler, noter)
 * et celles de l'agent (appeler le suivant, servir, absent, rappel, transfert).
 */
public interface TicketService {

    // ---------------- Citoyen ----------------

    /**
     * Crée un ticket en attente pour le service demandé.
     * Le numéro (A001, A002...) est attribué par service et par jour.
     */
    TicketResponse create(CreateTicketRequest request);

    /** Appelé après contrôle de l'affectation du guichet dans AgentWorkspaceService. */
    CounterTicketResponse createAuGuichet(CreateCounterTicketRequest request, ComptePersonnel agent);

    /** Renvoie le ticket du citoyen avec sa position actuelle dans la file. */
    TicketResponse getByToken(String accessToken);

    /** Annule le ticket du citoyen (seulement s'il est encore en attente). */
    TicketResponse cancel(String accessToken);

    /** Enregistre une seule note après le passage du citoyen. */
    TicketResponse rate(String accessToken, int rating);

    // ---------------- Agent ----------------

    /**
     * Appelle le prochain ticket parmi les services du guichet
     * (priorité la plus forte, puis le plus ancien).
     * Deux agents qui appellent au même instant obtiennent toujours deux tickets différents.
     */
    AgentTicketResponse callNext(Long counterId);

    /** CALLED → SERVED, et mise à jour de la durée moyenne du service. */
    AgentTicketResponse serve(Long ticketId);

    AgentTicketResponse serve(Long ticketId, Agent agent);

    /** CALLED → NO_SHOW : le citoyen ne s'est pas présenté. */
    AgentTicketResponse markNoShow(Long ticketId);

    /** Nouvel appel du même ticket (le délai d'absence repart de zéro). */
    AgentTicketResponse recall(Long ticketId);

    /** Renvoie le ticket en attente dans un autre service de la même agence, sans perdre sa place. */
    AgentTicketResponse transfer(Long ticketId, TransferRequest request);

    // ---------------- Tâches planifiées ----------------

    /**
     * Absences automatiques : chaque ticket appelé avant {@code limite} et resté sans réponse passe à NO_SHOW,
     * ce qui libère son guichet. Un rappel remet le délai à zéro.
     *
     * @return le nombre de tickets marqués absents
     */
    int marquerAbsencesAutomatiques(Instant limite);

    /**
     * Clôture de la journée : les tickets d'une agence encore en attente, pris jusqu'au jour {@code jusquAu} inclus,
     * passent à EXPIRED (ils ne seront jamais appelés).
     *
     * @return le nombre de tickets expirés
     */
    int cloturerJournee(Long branchId, LocalDate jusquAu);
}
