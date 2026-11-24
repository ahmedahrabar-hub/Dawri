package ma.dawri.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Signature HMAC des QR codes d'agence : sans la clé, impossible de fabriquer ou de détourner un QR code. */
class QrSigningServiceTest {

    private final QrSigningService service = new QrSigningService("cle-de-test");

    @Test
    void laSignatureDeLAgenceEstAcceptee() {
        assertThat(service.verifier(1L, service.signer(1L))).isTrue();
    }

    @Test
    void uneSignatureModifieeEstRefusee() {
        String signature = service.signer(1L);
        String modifiee = (signature.charAt(0) == 'A' ? 'B' : 'A') + signature.substring(1);
        assertThat(service.verifier(1L, modifiee)).isFalse();
    }

    @Test
    void leQrCodeDUneAgenceNeMarchePasPourUneAutre() {
        assertThat(service.verifier(2L, service.signer(1L))).isFalse();
    }

    @Test
    void uneAutreCleDonneUneAutreSignature() {
        assertThat(new QrSigningService("autre-cle").signer(1L)).isNotEqualTo(service.signer(1L));
    }

    @Test
    void uneSignatureAbsenteEstRefusee() {
        assertThat(service.verifier(1L, null)).isFalse();
        assertThat(service.verifier(1L, "")).isFalse();
    }
}
