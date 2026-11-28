package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AdminBranchResponse;
import ma.dawri.dto.ClosureDayRequest;
import ma.dawri.dto.ClosureDayResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.service.ClosureService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class ClosureController {
    private final ClosureService service;

    @GetMapping("/api/admin/holidays")
    public List<ClosureDayResponse> holidays(@AuthenticationPrincipal ComptePersonnel admin) {
        return service.joursFeries(admin);
    }

    @PutMapping("/api/admin/holidays/{date}")
    public ClosureDayResponse saveHoliday(@AuthenticationPrincipal ComptePersonnel admin,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Valid @RequestBody ClosureDayRequest request) {
        return service.enregistrerJourFerie(admin, date, request.active());
    }

    @GetMapping("/api/responsable/branches")
    public List<AdminBranchResponse> branches(@AuthenticationPrincipal ComptePersonnel responsable) {
        return service.agences(responsable);
    }

    @GetMapping("/api/responsable/branches/{branchId}/closures")
    public List<ClosureDayResponse> closures(@AuthenticationPrincipal ComptePersonnel responsable,
            @PathVariable Long branchId) {
        return service.fermetures(responsable, branchId);
    }

    @PutMapping("/api/responsable/branches/{branchId}/closures/{date}")
    public ClosureDayResponse saveClosure(@AuthenticationPrincipal ComptePersonnel responsable,
            @PathVariable Long branchId, @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Valid @RequestBody ClosureDayRequest request) {
        return service.enregistrerFermeture(responsable, branchId, date, request.active());
    }
}
