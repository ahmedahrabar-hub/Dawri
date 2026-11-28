package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.ActionLogOptions;
import ma.dawri.dto.ActionLogPage;
import ma.dawri.dto.ActionLogResponse;
import ma.dawri.dto.AdminBranchResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.ActionLog;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Role;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.repository.ActionLogRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ActionLogService {
    private final ActionLogRepository repository;
    private final BranchRepository branches;
    private final UserRepository users;
    private final Clock clock;

    /** Le journal et l'opération métier sont validés ou annulés ensemble. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enregistrer(ComptePersonnel actor, ActionType action, String targetType,
                            Long targetId, Long branchId, String details) {
        repository.save(new ActionLog(clock.instant(), actor, action, targetType, targetId, branchId, details));
    }

    /** Les appels sans personnel connecté proviennent notamment des tâches et tests de concurrence. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enregistrerCourant(ActionType action, String targetType, Long targetId, Long branchId, String details) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ComptePersonnel actor) {
            enregistrer(actor, action, targetType, targetId, branchId, details);
        }
    }

    @Transactional(readOnly = true)
    public ActionLogPage rechercher(ComptePersonnel lecteur, Long branchId, Long actorId,
                                    ActionType action, Instant from, Instant until, int page) {
        verifierLecteur(lecteur);
        if (page < 0 || (from != null && until != null && !from.isBefore(until))) {
            throw new BusinessRuleException("Page ou intervalle de dates invalide");
        }
        var resultat = repository.rechercher(lecteur.organizationId(), branchId, actorId, action, from, until,
                PageRequest.of(page, 25));
        return new ActionLogPage(resultat.getContent().stream().map(ActionLogResponse::of).toList(),
                page, resultat.getTotalPages(), resultat.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ActionLogOptions options(ComptePersonnel lecteur) {
        verifierLecteur(lecteur);
        return new ActionLogOptions(branches.findByOrganizationIdOrderByIdAsc(lecteur.organizationId()).stream()
                .map(AdminBranchResponse::of).toList(),
                users.findByOrganizationIdOrderByIdAsc(lecteur.organizationId()).stream().map(ComptePersonnel::of).toList(),
                List.of(ActionType.values()));
    }

    private void verifierLecteur(ComptePersonnel lecteur) {
        if (lecteur.role() != Role.ADMINISTRATEUR && lecteur.role() != Role.RESPONSABLE) {
            throw new AccessDeniedException("Accès réservé au responsable et à l'administrateur");
        }
    }
}
