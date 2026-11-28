package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.RateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.service.TicketService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints publics du citoyen : prendre, consulter, annuler et noter son ticket.
 * Le jeton d'accès remplace l'authentification.
 */
@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    /** Prendre un ticket. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse create(@Valid @RequestBody CreateTicketRequest request) {
        return ticketService.create(request);
    }

    /** Consulter son ticket et sa position. */
    @GetMapping("/{token}")
    public TicketResponse getByToken(@PathVariable String token) {
        return ticketService.getByToken(token);
    }

    /** Annuler son ticket. */
    @DeleteMapping("/{token}")
    public TicketResponse cancel(@PathVariable String token) {
        return ticketService.cancel(token);
    }

    /** Noter le service après le passage au guichet. */
    @PostMapping("/{token}/rating")
    public TicketResponse rate(@PathVariable String token, @Valid @RequestBody RateTicketRequest request) {
        return ticketService.rate(token, request.rating().intValueExact());
    }
}
