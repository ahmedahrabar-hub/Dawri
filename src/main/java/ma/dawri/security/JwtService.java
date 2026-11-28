package ma.dawri.security;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class JwtService {

    private static final String EMETTEUR = "dawri";
    private static final String BEARER = "Bearer ";
    private static final String VERSION = "ver";
    private static final Duration VALIDITE = Duration.ofHours(1);

    private final Clock clock;
    private final UserService userService;
    private final NimbusJwtEncoder encodeur;
    private final NimbusJwtDecoder decodeur;

    public JwtService(@Value("${dawri.jwt.secret:}") String secret, Clock clock, UserService userService) {
        byte[] octets = secret.getBytes(StandardCharsets.UTF_8);
        if (secret.isBlank() || octets.length < 32) {
            throw new IllegalStateException("DAWRI_JWT_SECRET doit contenir au moins 32 octets");
        }
        var cle = new SecretKeySpec(octets, "HmacSHA256");
        this.clock = clock;
        this.userService = userService;
        this.encodeur = NimbusJwtEncoder.withSecretKey(cle).algorithm(MacAlgorithm.HS256).build();
        this.decodeur = NimbusJwtDecoder.withSecretKey(cle).macAlgorithm(MacAlgorithm.HS256).build();
        var dates = new JwtTimestampValidator(Duration.ZERO);
        dates.setClock(clock);
        decodeur.setJwtValidator(new DelegatingOAuth2TokenValidator<>(dates, new JwtIssuerValidator(EMETTEUR)));
    }

    public String emettre(UserService.Session session) {
        Instant maintenant = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMETTEUR)
                .subject(session.compte().id().toString())
                .issuedAt(maintenant)
                .expiresAt(maintenant.plus(VALIDITE))
                .claim(VERSION, session.versionJeton())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encodeur.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public UsernamePasswordAuthenticationToken authentifier(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            throw jetonInvalide();
        }
        String valeur = authorization.substring(BEARER.length()).strip();
        if (valeur.isEmpty()) {
            throw jetonInvalide();
        }

        Jwt jeton;
        long id;
        try {
            jeton = decodeur.decode(valeur);
            id = Long.parseLong(jeton.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            throw jetonInvalide();
        }
        if (jeton.getExpiresAt() == null || !clock.instant().isBefore(jeton.getExpiresAt())
                || !(jeton.getClaims().get(VERSION) instanceof Number version)) {
            throw jetonInvalide();
        }

        ComptePersonnel compte = userService.verifierJeton(id, version.intValue()).orElseThrow(this::jetonInvalide);
        return UsernamePasswordAuthenticationToken.authenticated(compte, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + compte.role().name())));
    }

    private BadCredentialsException jetonInvalide() {
        return new BadCredentialsException("Jeton de connexion invalide ou expiré");
    }
}
