package ma.dawri.service;

import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.dto.TransferRequest;
import ma.dawri.entity.Priority;
import ma.dawri.entity.ServiceType;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Défaut trouvé en test réel (étape 9) : un ticket B001 transféré vers un autre service
 * garde son numéro ; le ticket suivant du service B ne doit donc pas être un 2ᵉ « B001 ».
 */
@SpringBootTest
@ActiveProfiles("test")
class NumerotationApresTransfertTest {

    @Autowired private TicketService ticketService;
    @Autowired private ServiceTypeRepository serviceTypeRepository;
    @Autowired private TicketRepository ticketRepository;

    @Test
    void unTicketTransfereGardeSonNumeroQuiNEstJamaisRedonne() {
        // Les services de démonstration (DataInitializer) : A = Carte nationale, B = Passeport, même agence
        List<ServiceType> services = serviceTypeRepository.findAll();
        ServiceType a = services.stream().filter(s -> s.getPrefix().equals("A")).findFirst().orElseThrow();
        ServiceType b = services.stream().filter(s -> s.getPrefix().equals("B")).findFirst().orElseThrow();

        TicketResponse premier = ticketService.create(new CreateTicketRequest(b.getId(), Priority.NORMAL, null));
        Long idPremier = ticketRepository.findByAccessToken(premier.accessToken()).orElseThrow().getId();

        AgentTicketResponse transfere = ticketService.transfer(idPremier, new TransferRequest(a.getId()));
        assertThat(transfere.number()).isEqualTo(premier.number());   // il garde son numéro

        TicketResponse suivant = ticketService.create(new CreateTicketRequest(b.getId(), Priority.NORMAL, null));
        assertThat(suivant.number()).isNotEqualTo(premier.number());  // pas de 2ᵉ B001
        assertThat(suivant.number()).startsWith("B");
    }
}
