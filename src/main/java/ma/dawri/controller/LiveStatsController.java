package ma.dawri.controller;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.LiveStatsResponse;
import ma.dawri.service.LiveStatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chiffres en direct pour le tableau de bord du responsable.
 * Accès public pour l'instant (DevSecurityConfig) ; réservé au rôle MANAGER avec la sécurité JWT d'Adnan.
 */
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class LiveStatsController {

    private final LiveStatsService liveStatsService;

    /** État de la journée ; les mises à jour suivantes arrivent sur /topic/branch/{id}/stats. */
    @GetMapping("/live")
    public LiveStatsResponse live(@RequestParam Long branchId) {
        return liveStatsService.calculer(branchId);
    }
}
