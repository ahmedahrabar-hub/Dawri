package ma.dawri.service.push;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/** Chiffrement aes128gcm Web Push, RFC 8291 §3 et §4. */
final class WebPushEncryption {
    private static final ECGenParameterSpec P256 = new ECGenParameterSpec("secp256r1");
    private static final int TAILLE_ENREGISTREMENT = 4096;
    private static final SecureRandom RANDOM = new SecureRandom();

    private WebPushEncryption() {
    }

    static ECPublicKey clePublique(byte[] octets) throws GeneralSecurityException {
        if (octets.length != 65 || octets[0] != 4) {
            throw new IllegalArgumentException("Clé publique P-256 invalide");
        }
        BigInteger x = new BigInteger(1, octets, 1, 32);
        BigInteger y = new BigInteger(1, octets, 33, 32);
        ECParameterSpec parametres = parametres();
        var courbe = parametres.getCurve();
        var p = ((ECFieldFp) courbe.getField()).getP();
        if (x.compareTo(p) >= 0 || y.compareTo(p) >= 0
                || !y.pow(2).mod(p).equals(x.pow(3).add(courbe.getA().multiply(x)).add(courbe.getB()).mod(p))) {
            throw new IllegalArgumentException("Point hors de la courbe P-256");
        }
        return (ECPublicKey) KeyFactory.getInstance("EC")
                .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), parametres));
    }

    static ECPrivateKey clePrivee(byte[] octets) throws GeneralSecurityException {
        ECParameterSpec parametres = parametres();
        BigInteger scalaire = new BigInteger(1, octets);
        if (octets.length != 32 || scalaire.signum() == 0 || scalaire.compareTo(parametres.getOrder()) >= 0) {
            throw new IllegalArgumentException("Clé privée P-256 invalide");
        }
        return (ECPrivateKey) KeyFactory.getInstance("EC")
                .generatePrivate(new ECPrivateKeySpec(scalaire, parametres));
    }

    private static ECParameterSpec parametres() throws GeneralSecurityException {
        AlgorithmParameters parametres = AlgorithmParameters.getInstance("EC");
        parametres.init(P256);
        return parametres.getParameterSpec(ECParameterSpec.class);
    }

    static byte[] decoder(String valeur) {
        return Base64.getUrlDecoder().decode(valeur);
    }

    static byte[] secretAuth(String valeur) {
        byte[] secret = decoder(valeur);
        if (secret.length != 16) throw new IllegalArgumentException("Secret d'abonnement invalide");
        return secret;
    }

    static byte[] chiffrer(byte[] message, byte[] cleNavigateur, byte[] auth) throws GeneralSecurityException {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("EC");
        generateur.initialize(P256);
        byte[] sel = new byte[16];
        RANDOM.nextBytes(sel);
        return chiffrer(message, cleNavigateur, auth, generateur.generateKeyPair(), sel);
    }

    static byte[] chiffrer(byte[] message, byte[] cleNavigateur, byte[] auth, KeyPair paire, byte[] sel)
            throws GeneralSecurityException {
        if (message.length > TAILLE_ENREGISTREMENT - 103) {
            throw new IllegalArgumentException("Message Web Push trop long");
        }
        ECPublicKey publique = (ECPublicKey) paire.getPublic();
        byte[] cleServeur = ByteBuffer.allocate(65).put((byte) 4)
                .put(coordonnee(publique.getW().getAffineX())).put(coordonnee(publique.getW().getAffineY())).array();

        KeyAgreement ecdh = KeyAgreement.getInstance("ECDH");
        ecdh.init(paire.getPrivate());
        ecdh.doPhase(clePublique(cleNavigateur), true);
        byte[] info = ByteBuffer.allocate(144).put(ascii("WebPush: info\0"))
                .put(cleNavigateur).put(cleServeur).array();
        byte[] ikm = developper(hmac(auth, ecdh.generateSecret()), info, 32);
        byte[] prk = hmac(sel, ikm);
        byte[] cle = developper(prk, ascii("Content-Encoding: aes128gcm\0"), 16);
        byte[] nonce = developper(prk, ascii("Content-Encoding: nonce\0"), 12);

        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cle, "AES"), new GCMParameterSpec(128, nonce));
        byte[] chiffre = aes.doFinal(ByteBuffer.allocate(message.length + 1).put(message).put((byte) 2).array());
        return ByteBuffer.allocate(21 + cleServeur.length + chiffre.length)
                .put(sel).putInt(TAILLE_ENREGISTREMENT).put((byte) cleServeur.length).put(cleServeur).put(chiffre).array();
    }

    private static byte[] coordonnee(BigInteger nombre) {
        byte[] source = nombre.toByteArray();
        byte[] resultat = new byte[32];
        int taille = Math.min(32, source.length);
        System.arraycopy(source, source.length - taille, resultat, resultat.length - taille, taille);
        return resultat;
    }

    private static byte[] developper(byte[] prk, byte[] info, int taille) throws GeneralSecurityException {
        byte[] bloc = ByteBuffer.allocate(info.length + 1).put(info).put((byte) 1).array();
        return Arrays.copyOf(hmac(prk, bloc), taille);
    }

    private static byte[] hmac(byte[] cle, byte[] message) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(cle, "HmacSHA256"));
        return mac.doFinal(message);
    }

    private static byte[] ascii(String valeur) {
        return valeur.getBytes(StandardCharsets.US_ASCII);
    }
}
