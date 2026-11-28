package ma.dawri.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.Organization;
import ma.dawri.entity.ServiceType;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

/**
 * Insère des données de démonstration au premier démarrage :
 * une organisation, une agence, 2 services et 3 guichets.
 * Ne fait rien si la base contient déjà une organisation.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final CounterRepository counterRepository;
    private final TicketRepository ticketRepository;

    @Override
    @Transactional
    public void run(String... args) {
        // Tickets créés avant l'ajout du vieillissement : on leur calcule leur rang dans la file
        int rattrapes = ticketRepository.rattraperRangs();
        if (rattrapes > 0) {
            log.info("Rang dans la file calculé pour {} ticket(s) existant(s)", rattrapes);
        }

        if (organizationRepository.count() > 0) {
            log.info("Données de démo déjà présentes : rien à insérer");
            return;
        }

        Organization prefecture = organizationRepository.save(
                new Organization("Préfecture de Casablanca"));

        Branch maarif = branchRepository.save(new Branch(
                "Annexe Maârif", "Boulevard Zerktouni, Casablanca",
                LocalTime.of(8, 30), LocalTime.of(16, 30), prefecture));

        ServiceType cin = serviceTypeRepository.save(
                new ServiceType("Carte nationale", "A", 300, maarif));   // 5 min
        ServiceType passeport = serviceTypeRepository.save(
                new ServiceType("Passeport", "B", 420, maarif));         // 7 min

        // Guichet 1 : carte nationale uniquement, ouvert
        Counter g1 = new Counter(1, maarif);
        g1.addService(cin);
        g1.open();

        // Guichet 2 : les deux services, ouvert
        Counter g2 = new Counter(2, maarif);
        g2.addService(cin);
        g2.addService(passeport);
        g2.open();

        // Guichet 3 : passeport uniquement, reste fermé
        Counter g3 = new Counter(3, maarif);
        g3.addService(passeport);

        counterRepository.save(g1);
        counterRepository.save(g2);
        counterRepository.save(g3);

        log.info("Données de démo insérées : 1 agence, 2 services, 3 guichets");
    }
}