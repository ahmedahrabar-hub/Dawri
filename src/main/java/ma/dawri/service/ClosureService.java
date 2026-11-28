package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AdminBranchResponse;
import ma.dawri.dto.ClosureDayResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.ExceptionalClosure;
import ma.dawri.entity.Holiday;
import ma.dawri.entity.Role;
import ma.dawri.exception.BranchClosedException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.ExceptionalClosureRepository;
import ma.dawri.repository.HolidayRepository;
import ma.dawri.repository.OrganizationRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ClosureService {
    private final OrganizationRepository organizations;
    private final BranchRepository branches;
    private final HolidayRepository holidays;
    private final ExceptionalClosureRepository closures;
    private final ActionLogService journal;

    public boolean estFermee(Long branchId, LocalDate date) {
        return branches.estFermeeLe(branchId, date);
    }

    public void verifierJourOuvert(Long branchId, LocalDate date) {
        if (estFermee(branchId, date)) throw new BranchClosedException();
    }

    @Transactional(readOnly = true)
    public List<ClosureDayResponse> joursFeries(ComptePersonnel admin) {
        verifierRole(admin, Role.ADMINISTRATEUR);
        return holidays.findByOrganizationIdOrderByDateDesc(admin.organizationId()).stream()
                .map(h -> new ClosureDayResponse(h.getDate(), h.isActive())).toList();
    }

    @Transactional
    public ClosureDayResponse enregistrerJourFerie(ComptePersonnel admin, LocalDate date, boolean actif) {
        verifierRole(admin, Role.ADMINISTRATEUR);
        // Le verrou de l'organisation couvre aussi la première insertion de la date.
        var organisation = organizations.findByIdForUpdate(admin.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organisation introuvable"));
        var ferie = holidays.findByOrganizationIdAndDate(organisation.getId(), date).orElse(null);
        if (ferie == null) {
            if (!actif) throw new ResourceNotFoundException("Jour férié introuvable");
            ferie = holidays.save(new Holiday(organisation, date));
            journal.enregistrer(admin, ActionType.CREATION, "JOUR_FERIE", ferie.getId(), null, date.toString());
        } else if (ferie.isActive() != actif) {
            ferie.setActive(actif);
            journal.enregistrer(admin, actif ? ActionType.REACTIVATION : ActionType.DESACTIVATION,
                    "JOUR_FERIE", ferie.getId(), null, date.toString());
        }
        return new ClosureDayResponse(date, actif);
    }

    @Transactional(readOnly = true)
    public List<AdminBranchResponse> agences(ComptePersonnel responsable) {
        verifierRole(responsable, Role.RESPONSABLE);
        return branches.findByOrganizationIdOrderByIdAsc(responsable.organizationId()).stream()
                .map(AdminBranchResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public List<ClosureDayResponse> fermetures(ComptePersonnel responsable, Long branchId) {
        verifierRole(responsable, Role.RESPONSABLE);
        if (!branches.existsByIdAndOrganizationId(branchId, responsable.organizationId())) {
            throw new ResourceNotFoundException("Agence introuvable");
        }
        return closures.findByBranchIdOrderByDateDesc(branchId).stream()
                .map(c -> new ClosureDayResponse(c.getDate(), c.isActive())).toList();
    }

    @Transactional
    public ClosureDayResponse enregistrerFermeture(ComptePersonnel responsable, Long branchId, LocalDate date,
                                                   boolean actif) {
        verifierRole(responsable, Role.RESPONSABLE);
        var agence = branches.findByIdAndOrganizationId(branchId, responsable.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Agence introuvable"));
        var fermeture = closures.findByBranchIdAndDate(branchId, date).orElse(null);
        if (fermeture == null) {
            if (!actif) throw new ResourceNotFoundException("Fermeture introuvable");
            fermeture = closures.save(new ExceptionalClosure(agence, date));
            journal.enregistrer(responsable, ActionType.CREATION, "FERMETURE_AGENCE", fermeture.getId(),
                    branchId, date.toString());
        } else if (fermeture.isActive() != actif) {
            fermeture.setActive(actif);
            journal.enregistrer(responsable, actif ? ActionType.REACTIVATION : ActionType.DESACTIVATION,
                    "FERMETURE_AGENCE", fermeture.getId(), branchId, date.toString());
        }
        return new ClosureDayResponse(date, actif);
    }

    private void verifierRole(ComptePersonnel personnel, Role role) {
        if (personnel.role() != role) throw new AccessDeniedException("Accès refusé");
    }
}
