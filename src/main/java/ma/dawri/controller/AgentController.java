package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CounterResponse;
import ma.dawri.dto.TransferRequest;
import ma.dawri.service.CounterService;
import ma.dawri.service.TicketService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de l'agent de guichet : état du guichet, appel et issue du passage.
 * Accès public pour l'instant (DevSecurityConfig) ; réservé au rôle AGENT avec la sécurité JWT d'Adnan.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AgentController {

    private final TicketService ticketService;
    private final CounterService counterService;

    // ---------------- Guichet ----------------

    @PostMapping("/counters/{counterId}/open")
    public CounterResponse open(@PathVariable Long counterId) {
        return counterService.open(counterId);
    }

    @PostMapping("/counters/{counterId}/pause")
    public CounterResponse pause(@PathVariable Long counterId) {
        return counterService.pause(counterId);
    }

    @PostMapping("/counters/{counterId}/close")
    public CounterResponse close(@PathVariable Long counterId) {
        return counterService.close(counterId);
    }

    /** Appeler le prochain ticket à ce guichet. */
    @PostMapping("/counters/{counterId}/call-next")
    public AgentTicketResponse callNext(@PathVariable Long counterId) {
        return ticketService.callNext(counterId);
    }

    // ---------------- Issue du passage ----------------

    @PostMapping("/tickets/{ticketId}/serve")
    public AgentTicketResponse serve(@PathVariable Long ticketId) {
        return ticketService.serve(ticketId);
    }

    @PostMapping("/tickets/{ticketId}/no-show")
    public AgentTicketResponse markNoShow(@PathVariable Long ticketId) {
        return ticketService.markNoShow(ticketId);
    }

    @PostMapping("/tickets/{ticketId}/recall")
    public AgentTicketResponse recall(@PathVariable Long ticketId) {
        return ticketService.recall(ticketId);
    }

    @PostMapping("/tickets/{ticketId}/transfer")
    public AgentTicketResponse transfer(@PathVariable Long ticketId,
                                        @Valid @RequestBody TransferRequest request) {
        return ticketService.transfer(ticketId, request);
    }
}
