package ma.dawri.controller;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.ActionLogOptions;
import ma.dawri.dto.ActionLogPage;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.ActionType;
import ma.dawri.service.ActionLogService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.time.Instant;

@RestController
@RequestMapping("/api/action-logs")
@RequiredArgsConstructor
public class ActionLogController {
    private final ActionLogService service;

    @GetMapping
    public ResponseEntity<ActionLogPage> rechercher(@AuthenticationPrincipal ComptePersonnel lecteur,
            @RequestParam(required = false) Long branchId, @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) ActionType action, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant until, @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.rechercher(lecteur, branchId, actorId, action, from, until, page));
    }

    @GetMapping("/options")
    public ResponseEntity<ActionLogOptions> options(@AuthenticationPrincipal ComptePersonnel lecteur) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.options(lecteur));
    }
}
