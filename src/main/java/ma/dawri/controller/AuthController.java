package ma.dawri.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.dawri.dto.ChangePasswordRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.LoginRequest;
import ma.dawri.dto.LoginResponse;
import ma.dawri.security.JwtService;
import ma.dawri.service.UserService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final JwtService jwtService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        UserService.Session session = userService.connecter(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new LoginResponse(jwtService.emettre(session), session.compte()));
    }

    @GetMapping("/me")
    public ResponseEntity<ComptePersonnel> me(@AuthenticationPrincipal ComptePersonnel compte) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(compte);
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal ComptePersonnel compte,
                         @Valid @RequestBody ChangePasswordRequest request) {
        userService.changerMotDePasse(compte.id(), request);
    }
}
