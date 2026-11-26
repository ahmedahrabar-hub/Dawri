package ma.dawri.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * Signature du QR code affiché à l'entrée de chaque agence.
 *
 * Le QR code contient l'adresse de prise de ticket et une signature HMAC-SHA256 de l'agence,
 * calculée avec une clé secrète connue du serveur seul. Sans la clé, impossible de fabriquer
 * un QR code valide pour une agence, ni de réutiliser celui d'une agence pour une autre :
 * un ticket marqué « pris sur place » vient vraiment du QR code affiché dans l'agence.
 *
 * La clé vient de la variable d'environnement DAWRI_QR_SECRET ; la valeur par défaut ne sert qu'en développement.
 */
@Service
public class QrSigningService {

    private static final String ALGORITHME = "HmacSHA256";

    private final byte[] cle;

    public QrSigningService(@Value("${dawri.qr-secret}") String secret) {
        this.cle = secret.getBytes(StandardCharsets.UTF_8);
    }

    /** Signature de l'agence : 22 caractères (128 bits du HMAC), utilisables dans une adresse web. */
    public String signer(Long branchId) {
        try {
            Mac mac = Mac.getInstance(ALGORITHME);
            mac.init(new SecretKeySpec(cle, ALGORITHME));
            byte[] hmac = mac.doFinal(("dawri-agence:" + branchId).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(java.util.Arrays.copyOf(hmac, 16));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }

    /**
     * Vérifie une signature lue dans un QR code.
     * Comparaison en temps constant (MessageDigest.isEqual) : la durée de la vérification
     * ne révèle pas combien de caractères étaient justes.
     */
    public boolean verifier(Long branchId, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        byte[] attendue = signer(branchId).getBytes(StandardCharsets.US_ASCII);
        byte[] recue = signature.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(attendue, recue);
    }
}
