package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AdminBranchRequest;
import ma.dawri.dto.AdminBranchResponse;
import ma.dawri.dto.AdminCounterRequest;
import ma.dawri.dto.AdminCounterResponse;
import ma.dawri.dto.AdminServiceRequest;
import ma.dawri.dto.AdminServiceResponse;
import ma.dawri.dto.AdminUserRequest;
import ma.dawri.dto.AdminUserResponse;
import ma.dawri.dto.AssignCounterRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.service.AdminService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private final AdminService service;

    @GetMapping("/branches")
    public List<AdminBranchResponse> branches(@AuthenticationPrincipal ComptePersonnel admin) {
        return service.agences(admin);
    }

    @PostMapping("/branches")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminBranchResponse createBranch(@AuthenticationPrincipal ComptePersonnel admin,
                                            @Valid @RequestBody AdminBranchRequest request) {
        return service.enregistrerAgence(admin, null, request);
    }

    @PutMapping("/branches/{branchId}")
    public AdminBranchResponse updateBranch(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId,
                                            @Valid @RequestBody AdminBranchRequest request) {
        return service.enregistrerAgence(admin, branchId, request);
    }

    @GetMapping("/branches/{branchId}/services")
    public List<AdminServiceResponse> services(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId) {
        return service.services(admin, branchId);
    }

    @PostMapping("/branches/{branchId}/services")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminServiceResponse createService(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId,
                                              @Valid @RequestBody AdminServiceRequest request) {
        return service.enregistrerService(admin, branchId, null, request);
    }

    @PutMapping("/branches/{branchId}/services/{id}")
    public AdminServiceResponse updateService(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId,
                                              @PathVariable Long id, @Valid @RequestBody AdminServiceRequest request) {
        return service.enregistrerService(admin, branchId, id, request);
    }

    @GetMapping("/branches/{branchId}/counters")
    public List<AdminCounterResponse> counters(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId) {
        return service.guichets(admin, branchId);
    }

    @PostMapping("/branches/{branchId}/counters")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCounterResponse createCounter(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId,
                                              @Valid @RequestBody AdminCounterRequest request) {
        return service.enregistrerGuichet(admin, branchId, null, request);
    }

    @PutMapping("/branches/{branchId}/counters/{id}")
    public AdminCounterResponse updateCounter(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long branchId,
                                              @PathVariable Long id, @Valid @RequestBody AdminCounterRequest request) {
        return service.enregistrerGuichet(admin, branchId, id, request);
    }

    @GetMapping("/users")
    public List<AdminUserResponse> users(@AuthenticationPrincipal ComptePersonnel admin) {
        return service.utilisateurs(admin);
    }

    @PutMapping("/users/{id}")
    public AdminUserResponse updateUser(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long id,
                                        @Valid @RequestBody AdminUserRequest request) {
        return service.modifierUtilisateur(admin, id, request);
    }

    @PutMapping("/users/{id}/counter")
    public AdminUserResponse assign(@AuthenticationPrincipal ComptePersonnel admin, @PathVariable Long id,
                                    @Valid @RequestBody AssignCounterRequest request) {
        return service.affecter(admin, id, request.counterId());
    }
}
