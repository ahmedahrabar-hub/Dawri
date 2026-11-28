package ma.dawri.controller;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.HeatmapResponse;
import ma.dawri.dto.HistoricalStatsResponse;
import ma.dawri.dto.LiveStatsResponse;
import ma.dawri.service.HistoricalStatsService;
import ma.dawri.service.LiveStatsService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chiffres en direct pour le tableau de bord du responsable.
 * Accès réservé au rôle RESPONSABLE.
 */
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class LiveStatsController {

    private final LiveStatsService liveStatsService;
    private final HistoricalStatsService historique;

    /** État de la journée ; les mises à jour suivantes arrivent sur /topic/branch/{id}/stats. */
    @GetMapping("/live")
    public LiveStatsResponse live(@AuthenticationPrincipal ComptePersonnel responsable, @RequestParam Long branchId) {
        historique.verifierAgence(responsable, branchId);
        return liveStatsService.calculer(branchId);
    }

    @GetMapping("/history")
    public HistoricalStatsResponse history(@AuthenticationPrincipal ComptePersonnel responsable,
            @RequestParam Long branchId, @RequestParam(required = false) Long serviceTypeId) {
        return historique.historique(responsable, branchId, serviceTypeId);
    }

    @GetMapping("/heatmap")
    public HeatmapResponse heatmap(@RequestParam Long branchId, @RequestParam(required = false) Long serviceTypeId) {
        return historique.cartePublique(branchId, serviceTypeId);
    }
}
