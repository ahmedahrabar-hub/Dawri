package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.AgentWorkspaceResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CounterResponse;
import ma.dawri.dto.CounterTicketResponse;
import ma.dawri.dto.CreateCounterTicketRequest;
import ma.dawri.dto.QueueSnapshot;
import ma.dawri.dto.TransferRequest;
import ma.dawri.entity.CounterStatus;
import ma.dawri.service.AgentWorkspaceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de l'agent de guichet : état du guichet, appel et issue du passage.
 * Accès réservé au rôle AGENT.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AgentController {

    private final AgentWorkspaceService agents;

    // ---------------- Lecture (à l'ouverture de la page de l'agent) ----------------

    @GetMapping("/agent/counter")
    public AgentWorkspaceResponse poste(@AuthenticationPrincipal ComptePersonnel agent) {
        return agents.poste(agent);
    }

    /** Le ticket en cours à ce guichet : 200 avec le ticket, ou 204 si le guichet est libre. */
    @GetMapping("/counters/{counterId}/current")
    public ResponseEntity<AgentTicketResponse> current(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long counterId) {
        return agents.current(agent, counterId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** La file d'un service, au même format que les mises à jour en direct. */
    @GetMapping("/services/{serviceTypeId}/queue")
    public QueueSnapshot queue(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long serviceTypeId) {
        return agents.queue(agent, serviceTypeId);
    }

    // ---------------- Guichet ----------------

    @PostMapping("/counters/{counterId}/open")
    public CounterResponse open(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long counterId) {
        return agents.changerEtat(agent, counterId, CounterStatus.OPEN);
    }

    @PostMapping("/counters/{counterId}/pause")
    public CounterResponse pause(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long counterId) {
        return agents.changerEtat(agent, counterId, CounterStatus.PAUSED);
    }

    @PostMapping("/counters/{counterId}/close")
    public CounterResponse close(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long counterId) {
        return agents.changerEtat(agent, counterId, CounterStatus.CLOSED);
    }

    /** Appeler le prochain ticket à ce guichet. */
    @PostMapping("/counters/{counterId}/call-next")
    public AgentTicketResponse callNext(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long counterId) {
        return agents.callNext(agent, counterId);
    }

    @PostMapping("/agent/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public CounterTicketResponse create(@AuthenticationPrincipal ComptePersonnel agent,
                                        @Valid @RequestBody CreateCounterTicketRequest demande) {
        return agents.creerTicket(agent, demande);
    }

    // ---------------- Issue du passage ----------------

    @PostMapping("/tickets/{ticketId}/serve")
    public AgentTicketResponse serve(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long ticketId) {
        return agents.serve(agent, ticketId);
    }

    @PostMapping("/tickets/{ticketId}/no-show")
    public AgentTicketResponse markNoShow(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long ticketId) {
        return agents.markNoShow(agent, ticketId);
    }

    @PostMapping("/tickets/{ticketId}/recall")
    public AgentTicketResponse recall(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long ticketId) {
        return agents.recall(agent, ticketId);
    }

    @PostMapping("/tickets/{ticketId}/transfer")
    public AgentTicketResponse transfer(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable Long ticketId,
                                        @Valid @RequestBody TransferRequest request) {
        return agents.transfer(agent, ticketId, request);
    }
}
