package ma.dawri.service.push;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.entity.PushSubscription;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Component
public class WebPushClient {
    private static final Set<String> FOURNISSEURS = Set.of("fcm.googleapis.com", "android.googleapis.com",
            "updates.push.services.mozilla.com", "web.push.apple.com");
    private static final int DELAI_HTTP_MS = 4_000;

    private final String publicKey;
    private final String subject;
    private final ECDSASigner signer;

    public WebPushClient(@Value("${dawri.push.public-key:}") String publicKey,
                         @Value("${dawri.push.private-key:}") String privateKey,
                         @Value("${dawri.push.subject:}") String subject) {
        this.publicKey = publicKey.strip().replaceFirst("=+$", "");
        this.subject = subject.strip();
        if (publicKey.isBlank() && privateKey.isBlank()) {
            signer = null;
            return;
        }
        try {
            URI contact = URI.create(this.subject);
            if (!("https".equals(contact.getScheme()) && contact.getHost() != null)
                    && !("mailto".equals(contact.getScheme()) && contact.getSchemeSpecificPart().contains("@"))) {
                throw new IllegalArgumentException();
            }
            var publique = WebPushEncryption.clePublique(WebPushEncryption.decoder(this.publicKey));
            signer = new ECDSASigner(WebPushEncryption.clePrivee(WebPushEncryption.decoder(privateKey.strip())));
            if (!jeton("https://fcm.googleapis.com", Instant.now()).verify(new ECDSAVerifier(publique))) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException | GeneralSecurityException | JOSEException e) {
            throw new IllegalStateException("VAPID : configurez une paire P-256 et un contact mailto: ou HTTPS valides");
        }
    }

    public boolean actif() {
        return signer != null;
    }

    public String clePublique() {
        return publicKey;
    }

    public boolean abonnementValide(String adresse, String p256dh, String auth) {
        try {
            endpoint(adresse);
            WebPushEncryption.clePublique(WebPushEncryption.decoder(p256dh));
            WebPushEncryption.secretAuth(auth);
            return true;
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            return false;
        }
    }

    private static URI endpoint(String adresse) {
        URI uri = URI.create(adresse);
        String hote = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null || uri.getFragment() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || !(FOURNISSEURS.contains(hote) || hote.endsWith(".notify.windows.com")
                    || hote.endsWith(".push.apple.com"))) {
            throw new IllegalArgumentException("Fournisseur Web Push invalide");
        }
        return uri;
    }

    public Resultat envoyer(PushSubscription subscription, byte[] message, Instant maintenant) {
        HttpsURLConnection connexion = null;
        try {
            URI uri = endpoint(subscription.getEndpoint());
            String audience = "https://" + uri.getHost().toLowerCase(Locale.ROOT);
            byte[] chiffre = WebPushEncryption.chiffrer(message, WebPushEncryption.decoder(subscription.getP256dh()),
                    WebPushEncryption.secretAuth(subscription.getAuth()));
            connexion = (HttpsURLConnection) uri.toURL().openConnection();
            connexion.setInstanceFollowRedirects(false);
            connexion.setConnectTimeout(DELAI_HTTP_MS);
            connexion.setReadTimeout(DELAI_HTTP_MS);
            connexion.setRequestMethod("POST");
            connexion.setRequestProperty("Authorization", "vapid t=" + jeton(audience, maintenant).serialize()
                    + ", k=" + publicKey);
            connexion.setRequestProperty("Content-Encoding", "aes128gcm");
            connexion.setRequestProperty("Content-Type", "application/octet-stream");
            connexion.setRequestProperty("TTL", "120");
            connexion.setFixedLengthStreamingMode(chiffre.length);
            connexion.setDoOutput(true);
            try (var sortie = connexion.getOutputStream()) {
                sortie.write(chiffre);
            }
            int code = connexion.getResponseCode();
            if (code >= 200 && code < 300) return new Resultat(Etat.ENVOYE, null);
            log.warn("Envoi Web Push refusé par le fournisseur (HTTP {})", code);
            return resultat(code, connexion.getHeaderField("Retry-After"), maintenant);
        } catch (IllegalArgumentException e) {
            return new Resultat(Etat.REFUSE, null);
        } catch (IOException | GeneralSecurityException | JOSEException e) {
            log.warn("Échec de l'envoi Web Push ({})", e.getClass().getSimpleName());
            return new Resultat(Etat.A_REESSAYER, null);
        } finally {
            if (connexion != null) connexion.disconnect();
        }
    }

    SignedJWT jeton(String audience, Instant maintenant) throws JOSEException {
        var donnees = new JWTClaimsSet.Builder().audience(audience).subject(subject)
                .expirationTime(Date.from(maintenant.plus(Duration.ofHours(12)))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.ES256), donnees);
        jwt.sign(signer);
        return jwt;
    }

    static Resultat resultat(int code, String retryAfter, Instant maintenant) {
        if (code == 404 || code == 410) return new Resultat(Etat.EXPIRE, null);
        if (code >= 300 && code < 500 && code != 401 && code != 403 && code != 408 && code != 429) {
            return new Resultat(Etat.REFUSE, null);
        }
        return new Resultat(Etat.A_REESSAYER, reessayerApres(retryAfter, maintenant));
    }

    private static Instant reessayerApres(String valeur, Instant maintenant) {
        if (valeur == null || valeur.isBlank()) return null;
        try {
            long secondes = Long.parseLong(valeur);
            return maintenant.plusSeconds(Math.clamp(secondes, 0, 86_400));
        } catch (NumberFormatException e) {
            try {
                return ZonedDateTime.parse(valeur, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            } catch (DateTimeParseException ignore) {
                return null;
            }
        }
    }

    public enum Etat { ENVOYE, EXPIRE, REFUSE, A_REESSAYER }

    public record Resultat(Etat etat, Instant reessayerApres) {
    }
}
