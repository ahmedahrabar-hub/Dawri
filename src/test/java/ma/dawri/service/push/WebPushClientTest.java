package ma.dawri.service.push;

import com.nimbusds.jose.crypto.ECDSAVerifier;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.time.Instant;

import static ma.dawri.service.push.WebPushEncryption.decoder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushClientTest {
    private static final String PUBLIQUE = "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIg"
            + "Dll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
    private static final String PRIVEE = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";
    private static final String NAVIGATEUR = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcx"
            + "aOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    private static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";
    private static final Instant MAINTENANT = Instant.parse("2026-11-28T12:00:00Z");

    @Test
    void leChiffrementCorrespondAuVecteurPublieParLeRfc8291() throws Exception {
        var paire = new KeyPair(WebPushEncryption.clePublique(decoder(PUBLIQUE)),
                WebPushEncryption.clePrivee(decoder(PRIVEE)));
        byte[] message = decoder("V2hlbiBJIGdyb3cgdXAsIEkgd2FudCB0byBiZSBhIHdhdGVybWVsb24");
        byte[] chiffre = WebPushEncryption.chiffrer(message, decoder(NAVIGATEUR), decoder(AUTH), paire,
                decoder("DGv6ra1nlYgDCS1FRnbzlw"));
        assertThat(chiffre).isEqualTo(decoder("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
                + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPT"
                + "pK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN"));
    }

    @Test
    void vapidSignePourLeFournisseurAvecLesClesConfigurees() throws Exception {
        var client = new WebPushClient(PUBLIQUE, PRIVEE, "mailto:admin@dawri.test");
        var jeton = client.jeton("https://fcm.googleapis.com", MAINTENANT);
        assertThat(jeton.verify(new ECDSAVerifier(WebPushEncryption.clePublique(decoder(PUBLIQUE))))).isTrue();
        assertThat(jeton.getJWTClaimsSet().getAudience()).containsExactly("https://fcm.googleapis.com");
        assertThat(jeton.getJWTClaimsSet().getSubject()).isEqualTo("mailto:admin@dawri.test");
        assertThat(jeton.getJWTClaimsSet().getExpirationTime().toInstant()).isEqualTo(MAINTENANT.plusSeconds(43_200));
        assertThat(new WebPushClient("", "", "").actif()).isFalse();
        assertThatThrownBy(() -> new WebPushClient(NAVIGATEUR, PRIVEE, "mailto:admin@dawri.test"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("VAPID");
    }

    @Test
    void unAbonnementNecessiteUnFournisseurHttpsEtDesClesValides() {
        var client = new WebPushClient("", "", "");
        assertThat(client.abonnementValide("https://fcm.googleapis.com/fcm/send/test", NAVIGATEUR, AUTH)).isTrue();
        assertThat(client.abonnementValide("http://fcm.googleapis.com/fcm/send/test", NAVIGATEUR, AUTH)).isFalse();
        assertThat(client.abonnementValide("https://example.com/push", NAVIGATEUR, AUTH)).isFalse();
        assertThat(client.abonnementValide("https://fcm.googleapis.com:8443/push", NAVIGATEUR, AUTH)).isFalse();
        assertThat(client.abonnementValide("https://fcm.googleapis.com/push", "AQ", AUTH)).isFalse();
        assertThat(client.abonnementValide("https://fcm.googleapis.com/push", NAVIGATEUR, "AQ")).isFalse();
    }

    @Test
    void reessaieLesPannesEtRespecteRetryAfter() {
        assertThat(WebPushClient.resultat(410, "", MAINTENANT).etat()).isEqualTo(WebPushClient.Etat.EXPIRE);
        assertThat(WebPushClient.resultat(400, "", MAINTENANT).etat()).isEqualTo(WebPushClient.Etat.REFUSE);
        assertThat(WebPushClient.resultat(503, "", MAINTENANT).etat()).isEqualTo(WebPushClient.Etat.A_REESSAYER);
        assertThat(WebPushClient.resultat(429, "60", MAINTENANT).reessayerApres()).isEqualTo(MAINTENANT.plusSeconds(60));
    }
}
