package ma.dawri.controller;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.BranchResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.service.AdminService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import ma.dawri.dto.CounterResponse;
import ma.dawri.dto.DisplayMessage;
import ma.dawri.dto.QrResponse;
import ma.dawri.service.BranchService;
import ma.dawri.service.CounterService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Informations d'une agence : page d'accueil du citoyen, écran de la salle, choix du guichet de l'agent.
 */
@RestController
@RequestMapping("/api/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;
    private final CounterService counterService;
    private final AdminService adminService;

    /** L'agence et ses services, avec le nombre de personnes en attente et l'attente estimée. */
    @GetMapping("/{branchId}")
    public BranchResponse get(@PathVariable Long branchId) {
        return branchService.getPublicView(branchId);
    }

    /** Les derniers appels, pour l'écran de la salle à son ouverture. */
    @GetMapping("/{branchId}/calls")
    public List<DisplayMessage> recentCalls(@PathVariable Long branchId) {
        return branchService.recentCalls(branchId);
    }

    /**
     * Le QR code signé à imprimer à l'entrée de l'agence.
     * Réservé à l'administrateur de l'organisation.
     */
    @GetMapping("/{branchId}/qr")
    public QrResponse qr(@PathVariable Long branchId, @AuthenticationPrincipal ComptePersonnel admin) {
        adminService.verifierAgence(admin, branchId);
        return branchService.qrCode(branchId);
    }

    /** Les guichets de l'agence, pour que l'agent choisisse le sien. */
    @GetMapping("/{branchId}/counters")
    public List<CounterResponse> counters(@PathVariable Long branchId) {
        return counterService.listByBranch(branchId);
    }
}
