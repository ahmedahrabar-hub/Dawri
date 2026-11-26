package ma.dawri.controller;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.BranchResponse;
import ma.dawri.service.BranchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Informations publiques d'une agence (page d'accueil du citoyen).
 */
@RestController
@RequestMapping("/api/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;

    /** L'agence et ses services, avec le nombre de personnes en attente et l'attente estimée. */
    @GetMapping("/{branchId}")
    public BranchResponse get(@PathVariable Long branchId) {
        return branchService.getPublicView(branchId);
    }
}
