package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.AgentWorkspaceResponse;
import ma.dawri.dto.AppointmentResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CounterResponse;
import ma.dawri.dto.CounterTicketResponse;
import ma.dawri.dto.CreateCounterTicketRequest;
import ma.dawri.dto.QueueSnapshot;
import ma.dawri.dto.TransferRequest;
import ma.dawri.entity.Agent;
import ma.dawri.entity.Counter;
import ma.dawri.entity.CounterStatus;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.mapper.CounterMapper;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Périmètre des actions d'un agent connecté, commun à toutes ses routes HTTP. */
@Service
@RequiredArgsConstructor
@Transactional
public class AgentWorkspaceService {
    private final UserRepository users;
    private final CounterRepository counters;
    private final TicketRepository ticketRepository;
    private final AppointmentRepository appointmentRepository;
    private final CounterMapper counterMapper;
    private final CounterService counterService;
    private final TicketService tickets;
    private final AppointmentService rendezVous;
    private final QueueBroadcastService files;

    @Transactional(readOnly = true)
    public AgentWorkspaceResponse poste(ComptePersonnel compte) {
        Counter counter = poste(compte, false).guichet();
        return new AgentWorkspaceResponse(counter.getBranch().getId(), counterMapper.toResponse(counter),
                counter.getServices().stream().filter(ServiceType::isActive).map(ServiceType::getId).sorted().toList());
    }

    @Transactional(readOnly = true)
    public List<CounterResponse> guichets(ComptePersonnel compte, Long branchId) {
        Counter counter = poste(compte, false).guichet();
        if (!Objects.equals(counter.getBranch().getId(), branchId)) throw new AccessDeniedException("Agence hors affectation");
        return List.of(counterMapper.toResponse(counter));
    }

    @Transactional(readOnly = true)
    public Optional<AgentTicketResponse> current(ComptePersonnel compte, Long counterId) {
        verifierGuichet(poste(compte, false).guichet(), counterId);
        return counterService.currentTicket(counterId);
    }

    @Transactional(readOnly = true)
    public QueueSnapshot queue(ComptePersonnel compte, Long serviceId) {
        verifierService(poste(compte, false).guichet(), serviceId);
        return files.instantane(serviceId);
    }

    public CounterResponse changerEtat(ComptePersonnel compte, Long counterId, CounterStatus etat) {
        verifierGuichet(poste(compte, true).guichet(), counterId);
        return switch (etat) {
            case OPEN -> counterService.open(counterId);
            case PAUSED -> counterService.pause(counterId);
            case CLOSED -> counterService.close(counterId);
        };
    }

    public AgentTicketResponse callNext(ComptePersonnel compte, Long counterId) {
        verifierGuichet(poste(compte, true).guichet(), counterId);
        return tickets.callNext(counterId);
    }

    public AgentTicketResponse serve(ComptePersonnel compte, Long ticketId) {
        Poste poste = poste(compte, true);
        verifierTicket(poste.guichet(), ticketId);
        return tickets.serve(ticketId, poste.agent());
    }

    public AgentTicketResponse markNoShow(ComptePersonnel compte, Long ticketId) {
        verifierTicket(poste(compte, true).guichet(), ticketId);
        return tickets.markNoShow(ticketId);
    }

    public AgentTicketResponse recall(ComptePersonnel compte, Long ticketId) {
        verifierTicket(poste(compte, true).guichet(), ticketId);
        return tickets.recall(ticketId);
    }

    public AgentTicketResponse transfer(ComptePersonnel compte, Long ticketId, TransferRequest demande) {
        verifierTicket(poste(compte, true).guichet(), ticketId);
        return tickets.transfer(ticketId, demande);
    }

    public CounterTicketResponse creerTicket(ComptePersonnel compte, CreateCounterTicketRequest demande) {
        Counter counter = poste(compte, true).guichet();
        verifierService(counter, demande.serviceTypeId());
        if (!counter.getStatus().peutAppeler()) throw new BusinessRuleException("Ouvrez votre guichet pour créer un ticket");
        return tickets.createAuGuichet(demande, compte);
    }

    public AppointmentResponse pointer(ComptePersonnel compte, String token) {
        Counter counter = poste(compte, true).guichet();
        var rendezVous = appointmentRepository.findByTokenForUpdate(token)
                .filter(a -> Objects.equals(a.getServiceType().getBranch().getId(), counter.getBranch().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Rendez-vous introuvable"));
        return this.rendezVous.checkIn(compte, rendezVous.getAccessToken());
    }

    private Poste poste(ComptePersonnel compte, boolean ecriture) {
        if (compte.role() != Role.AGENT) throw new AccessDeniedException("Accès agent requis");
        // Même ordre que l'affectation administrative : compte, puis guichet.
        var user = (ecriture ? users.findByIdAndOrganizationId(compte.id(), compte.organizationId())
                : users.findById(compte.id())).orElseThrow(() -> new AccessDeniedException("Compte agent introuvable"));
        if (!(user instanceof Agent agent) || !agent.isActive()
                || !Objects.equals(agent.getOrganization().getId(), compte.organizationId())) {
            throw new AccessDeniedException("Accès agent requis");
        }
        Counter counter = agent.getCounter();
        if (counter != null && ecriture) counter = counters.findByIdForUpdate(counter.getId()).orElse(null);
        if (counter == null || !counter.isActive() || !counter.getBranch().isActive()
                || !Objects.equals(counter.getBranch().getOrganization().getId(), compte.organizationId())) {
            throw new BusinessRuleException("Aucun guichet actif ne vous est affecté. Contactez votre administrateur.");
        }
        return new Poste(agent, counter);
    }

    private void verifierGuichet(Counter counter, Long counterId) {
        if (!Objects.equals(counter.getId(), counterId)) throw new AccessDeniedException("Guichet hors affectation");
    }

    private void verifierService(Counter counter, Long serviceId) {
        if (counter.getServices().stream().noneMatch(s -> s.isActive() && Objects.equals(s.getId(), serviceId))) {
            throw new AccessDeniedException("Service hors affectation");
        }
    }

    private void verifierTicket(Counter counter, Long ticketId) {
        ticketRepository.findByIdAndCounterIdForUpdate(ticketId, counter.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Ticket introuvable à ce guichet"));
    }

    private record Poste(Agent agent, Counter guichet) { }
}
