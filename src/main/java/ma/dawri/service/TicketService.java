package ma.dawri.service;

import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;

/**
 * Opérations du citoyen sur son ticket.
 * Les opérations de l'agent (appeler, servir...) seront ajoutées aux étapes 4 et 5.
 */
public interface TicketService {

    /**
     * Crée un ticket en attente pour le service demandé.
     * Le numéro (A001, A002...) est attribué par service et par jour.
     */
    TicketResponse create(CreateTicketRequest request);

    /** Renvoie le ticket du citoyen avec sa position actuelle dans la file. */
    TicketResponse getByToken(String accessToken);

    /** Annule le ticket du citoyen (seulement s'il est encore en attente). */
    TicketResponse cancel(String accessToken);
}