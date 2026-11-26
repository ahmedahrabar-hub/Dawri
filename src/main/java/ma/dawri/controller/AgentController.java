package ma.dawri.controller;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.service.TicketService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de l'agent de guichet.
 * Accès public pour l'instant (DevSecurityConfig) ; réservé au rôle AGENT avec la sécurité JWT d'Adnan.
 */
@RestController
@RequestMapping("/api/counters")
@RequiredArgsConstructor
public class AgentController {

    private final TicketService ticketService;

    /** Appeler le prochain ticket à ce guichet. */
    @PostMapping("/{counterId}/call-next")
    public AgentTicketResponse callNext(@PathVariable Long counterId) {
        return ticketService.callNext(counterId);
    }
}
