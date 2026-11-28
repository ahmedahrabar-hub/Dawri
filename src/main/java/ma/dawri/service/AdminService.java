package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AdminBranchRequest;
import ma.dawri.dto.AdminBranchResponse;
import ma.dawri.dto.AdminCounterRequest;
import ma.dawri.dto.AdminCounterResponse;
import ma.dawri.dto.AdminServiceRequest;
import ma.dawri.dto.AdminServiceResponse;
import ma.dawri.dto.AdminUserRequest;
import ma.dawri.dto.AdminUserResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.Agent;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketStatus;
import ma.dawri.entity.User;
import ma.dawri.event.CounterEvent;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Configuration limitée à l'organisation de l'administrateur connecté. */
@Service
@RequiredArgsConstructor
@Transactional
public class AdminService {

    private final BranchRepository branches;
    private final OrganizationRepository organizations;
    private final ServiceTypeRepository services;
    private final CounterRepository counters;
    private final UserRepository users;
    private final TicketRepository tickets;
    private final ApplicationEventPublisher events;
    private final ActionLogService journal;

    @Transactional(readOnly = true)
    public List<AdminBranchResponse> agences(ComptePersonnel admin) {
        return branches.findByOrganizationIdOrderByIdAsc(organisation(admin)).stream()
                .map(AdminBranchResponse::of).toList();
    }

    public AdminBranchResponse enregistrerAgence(ComptePersonnel admin, Long id, AdminBranchRequest request) {
        Long org = organisation(admin);
        if (!request.openingTime().isBefore(request.closingTime())) {
            throw new BusinessRuleException("L'heure de fermeture doit suivre l'heure d'ouverture");
        }
        Branch branch = id == null ? new Branch() : agence(admin, id);
        ActionType action = actionConfiguration(id, branch.isActive(), request.active());
        if (id == null) branch.setOrganization(organizations.getReferenceById(org));
        branch.setName(request.name().strip());
        branch.setAddress(request.address());
        branch.setOpeningTime(request.openingTime());
        branch.setClosingTime(request.closingTime());
        branch.setActive(request.active());
        branches.saveAndFlush(branch);
        journal.enregistrer(admin, action, "AGENCE", branch.getId(), branch.getId(), null);
        return AdminBranchResponse.of(branch);
    }

    public List<AdminServiceResponse> services(ComptePersonnel admin, Long branchId) {
        agence(admin, branchId);
        return services.findByBranchIdOrderByIdAsc(branchId).stream().map(AdminServiceResponse::of).toList();
    }

    public AdminServiceResponse enregistrerService(ComptePersonnel admin, Long branchId, Long id,
                                                  AdminServiceRequest request) {
        Branch branch = agence(admin, branchId);
        ServiceType service = id == null ? new ServiceType() : services.findByIdForUpdate(id)
                .filter(s -> Objects.equals(s.getBranch().getId(), branchId))
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable"));
        boolean doublon = services.findByBranchIdOrderByIdAsc(branchId).stream()
                .anyMatch(s -> !Objects.equals(s.getId(), id) && s.getPrefix().equals(request.prefix()));
        if (doublon) throw new BusinessRuleException("Cette lettre est déjà utilisée dans l'agence");
        ActionType action = actionConfiguration(id, service.isActive(), request.active());
        service.setBranch(branch);
        service.setName(request.name().strip());
        service.setPrefix(request.prefix());
        service.setAvgServiceSeconds(request.avgServiceSeconds());
        service.setActive(request.active());
        services.saveAndFlush(service);
        journal.enregistrer(admin, action, "SERVICE", service.getId(), branchId, null);
        counters.findByBranchIdOrderByNumberAsc(branchId)
                .forEach(counter -> events.publishEvent(new CounterEvent(counter.getId())));
        return AdminServiceResponse.of(service);
    }

    public List<AdminCounterResponse> guichets(ComptePersonnel admin, Long branchId) {
        agence(admin, branchId);
        return counters.findByBranchIdOrderByNumberAsc(branchId).stream().map(AdminCounterResponse::of).toList();
    }

    public AdminCounterResponse enregistrerGuichet(ComptePersonnel admin, Long branchId, Long id,
                                                  AdminCounterRequest request) {
        Branch branch = agence(admin, branchId);
        Counter counter = id == null ? new Counter() : counters.findByIdForUpdate(id)
                .filter(c -> Objects.equals(c.getBranch().getId(), branchId))
                .orElseThrow(() -> new ResourceNotFoundException("Guichet introuvable"));
        if (id != null && tickets.existsByCounterIdAndStatus(id, TicketStatus.CALLED)) {
            throw new BusinessRuleException("Terminez le ticket appelé avant de modifier ce guichet");
        }
        if (counters.findByBranchIdOrderByNumberAsc(branchId).stream()
                .anyMatch(c -> !Objects.equals(c.getId(), id) && c.getNumber() == request.number())) {
            throw new BusinessRuleException("Ce numéro de guichet est déjà utilisé");
        }
        List<ServiceType> selection = services.findAllById(request.serviceIds());
        if (selection.size() != request.serviceIds().size()
                || selection.stream().anyMatch(s -> !Objects.equals(s.getBranch().getId(), branchId))) {
            throw new BusinessRuleException("Les services doivent appartenir à cette agence");
        }
        ActionType action = actionConfiguration(id, counter.isActive(), request.active());
        var anciensServices = counter.getServices().stream().map(ServiceType::getId)
                .collect(java.util.stream.Collectors.toSet());
        counter.setBranch(branch);
        counter.setNumber(request.number());
        // Fermer avant de changer les services assure une estimation cohérente pour l'ancienne file.
        counter.close();
        counter.setServices(new HashSet<>(selection));
        counter.setActive(request.active());
        counters.saveAndFlush(counter);
        journal.enregistrer(admin, action, "GUICHET", counter.getId(), branchId, null);
        events.publishEvent(new CounterEvent(counter.getId(), anciensServices));
        return AdminCounterResponse.of(counter);
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> utilisateurs(ComptePersonnel admin) {
        return users.findByOrganizationIdOrderByIdAsc(organisation(admin)).stream().map(AdminUserResponse::of).toList();
    }

    public AdminUserResponse modifierUtilisateur(ComptePersonnel admin, Long id, AdminUserRequest request) {
        User user = utilisateur(admin, id);
        if (Objects.equals(admin.id(), id) && !request.active()) {
            throw new BusinessRuleException("Vous ne pouvez pas désactiver votre propre compte");
        }
        ActionType action = actionConfiguration(id, user.isActive(), request.active());
        user.modifierCompte(request.email().strip().toLowerCase(Locale.ROOT), request.active());
        if (!request.active() && user instanceof Agent agent) agent.setCounter(null);
        users.saveAndFlush(user);
        journal.enregistrer(admin, action, "COMPTE", id, null, null);
        return AdminUserResponse.of(user);
    }

    public AdminUserResponse affecter(ComptePersonnel admin, Long userId, Long counterId) {
        User user = utilisateur(admin, userId);
        if (!(user instanceof Agent agent)) {
            throw new BusinessRuleException("Seul un agent peut être affecté à un guichet");
        }
        Counter counter = null;
        if (counterId != null) {
            counter = counters.findByIdForUpdate(counterId)
                    .filter(c -> Objects.equals(c.getBranch().getOrganization().getId(), admin.organizationId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Guichet introuvable"));
            if (!agent.isActive() || !counter.isActive() || !counter.getBranch().isActive()) {
                throw new BusinessRuleException("L'agent, le guichet et l'agence doivent être actifs");
            }
            Agent occupant = users.findAgentByCounterId(counterId).orElse(null);
            if (occupant != null && !Objects.equals(occupant.getId(), userId)) {
                throw new BusinessRuleException("Ce guichet est déjà affecté à un autre agent");
            }
        }
        agent.setCounter(counter);
        users.saveAndFlush(agent);
        journal.enregistrer(admin, ActionType.AFFECTATION, "COMPTE", userId,
                counter == null ? null : counter.getBranch().getId(),
                counterId == null ? "Sans affectation" : "Guichet " + counterId);
        return AdminUserResponse.of(agent);
    }

    public void verifierAgence(ComptePersonnel admin, Long branchId) {
        agence(admin, branchId);
    }

    private Branch agence(ComptePersonnel admin, Long id) {
        return branches.findByIdAndOrganizationId(id, organisation(admin))
                .orElseThrow(() -> new ResourceNotFoundException("Agence introuvable"));
    }

    private User utilisateur(ComptePersonnel admin, Long id) {
        return users.findByIdAndOrganizationId(id, organisation(admin))
                .orElseThrow(() -> new ResourceNotFoundException("Compte introuvable"));
    }

    private Long organisation(ComptePersonnel admin) {
        if (admin.role() != Role.ADMINISTRATEUR) throw new AccessDeniedException("Accès administrateur requis");
        return admin.organizationId();
    }

    private ActionType actionConfiguration(Long id, boolean ancienEtat, boolean actif) {
        if (id == null) return ActionType.CREATION;
        if (ancienEtat == actif) return ActionType.MODIFICATION;
        return actif ? ActionType.REACTIVATION : ActionType.DESACTIVATION;
    }
}
