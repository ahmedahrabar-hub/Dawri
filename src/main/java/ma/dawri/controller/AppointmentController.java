package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.AppointmentResponse;
import ma.dawri.dto.AppointmentSlotsResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateAppointmentRequest;
import ma.dawri.service.AppointmentService;
import ma.dawri.service.AgentWorkspaceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
public class AppointmentController {
    private final AppointmentService service;
    private final AgentWorkspaceService agents;

    @GetMapping("/api/appointments/slots")
    public ResponseEntity<AppointmentSlotsResponse> slots(@RequestParam Long serviceTypeId, @RequestParam LocalDate date) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.slots(serviceTypeId, date));
    }

    @PostMapping("/api/appointments")
    public ResponseEntity<AppointmentResponse> book(@Valid @RequestBody CreateAppointmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.book(request));
    }

    @GetMapping("/api/appointments/{token}")
    public ResponseEntity<AppointmentResponse> get(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(token));
    }

    @DeleteMapping("/api/appointments/{token}")
    public ResponseEntity<AppointmentResponse> cancel(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.cancel(token));
    }

    @PostMapping("/api/agent/appointments/{token}/check-in")
    public ResponseEntity<AppointmentResponse> checkIn(@AuthenticationPrincipal ComptePersonnel agent, @PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(agents.pointer(agent, token));
    }
}
