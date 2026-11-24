package ma.dawri.service;

import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.LiveStatsResponse;
import ma.dawri.dto.TicketResponse;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketSource;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.security.QrSigningService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalTime;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sécurité de la file : QR code signé, limite de tickets par téléphone, chiffres en direct. */
@SpringBootTest
@ActiveProfiles("test")
class SecuriteFileTest {

    @Autowired private TicketService ticketService;
    @Autowired private LiveStatsService liveStatsService;
    @Autowired private QrSigningService qrSigningService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private ServiceTypeRepository serviceTypeRepository;

    private Long agenceId;
    private Long serviceId;
    private String telephone;

    @BeforeEach
    void preparer() {
        String suffixe = UUID.randomUUID().toString().substring(0, 8);
        Organization org = organizationRepository.save(new Organization("Test sécurité " + suffixe));
        Branch agence = branchRepository.save(new Branch("Agence " + suffixe, null,
                LocalTime.of(0, 0), LocalTime.of(23, 59), org));
        ServiceType service = serviceTypeRepository.save(new ServiceType("Service test", "S", 300, agence));
        agenceId = agence.getId();
        serviceId = service.getId();
        // Un numéro neuf par test : la limite compte tous les tickets actifs de ce numéro
        telephone = "06" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private TicketResponse prendre(String phone, String qr) {
        return ticketService.create(new CreateTicketRequest(serviceId, Priority.NORMAL, phone, qr));
    }

    @Test
    void avecLeQrCodeDeLAgenceLeTicketEstMarqueSurPlace() {
        TicketResponse t = prendre(null, qrSigningService.signer(agenceId));
        assertThat(t.source()).isEqualTo(TicketSource.QR_CODE);
    }

    @Test
    void unFauxQrCodeEstRefuse() {
        assertThatThrownBy(() -> prendre(null, "faux-qr-code-fabrique"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("QR code invalide");
    }

    @Test
    void leQrCodeDUneAutreAgenceEstRefuse() {
        assertThatThrownBy(() -> prendre(null, qrSigningService.signer(agenceId + 1000)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void unTelephoneNeGardePasPlusDeDeuxTicketsActifs() {
        prendre(telephone, null);
        TicketResponse deuxieme = prendre(telephone, null);

        assertThatThrownBy(() -> prendre(telephone, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("déjà 2 tickets");

        // Après une annulation, il peut en reprendre un
        ticketService.cancel(deuxieme.accessToken());
        assertThat(prendre(telephone, null).number()).startsWith("S");
    }

    @Test
    void lesChiffresEnDirectSontLaSommeDesServices() {
        prendre(null, null);
        prendre(null, null);

        LiveStatsResponse stats = liveStatsService.calculer(agenceId);

        assertThat(stats.waiting()).isEqualTo(2);
        assertThat(stats.services()).hasSize(1);
        assertThat(stats.services().getFirst().waiting()).isEqualTo(stats.waiting());
    }
}
