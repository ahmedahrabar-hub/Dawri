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
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

/**
 * Profil « charge » uniquement : une agence de 20 guichets ouverts pour le test de charge k6.
 * Chaque guichet traite les deux services, comme dans une grande agence où les agents sont polyvalents.
 */
@Slf4j
@Component
@Profile("charge")
@RequiredArgsConstructor
public class ChargeDataInitializer implements CommandLineRunner {

    public static final String NOM_AGENCE = "Agence de charge";
    private static final int GUICHETS = 20;

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final CounterRepository counterRepository;

    @Override
    @Transactional
    public void run(String... args) {
        Organization org = organizationRepository.save(new Organization("Organisation de charge"));
        Branch agence = branchRepository.save(new Branch(NOM_AGENCE, "Test k6",
                LocalTime.of(0, 0), LocalTime.of(23, 59), org));
        ServiceType cin = serviceTypeRepository.save(new ServiceType("Carte nationale", "A", 240, agence));
        ServiceType passeport = serviceTypeRepository.save(new ServiceType("Passeport", "B", 300, agence));
        for (int numero = 1; numero <= GUICHETS; numero++) {
            Counter guichet = new Counter(numero, agence);
            guichet.addService(cin);
            guichet.addService(passeport);
            guichet.open();
            counterRepository.save(guichet);
        }
        log.warn("Profil charge : agence n°{} « {} » avec {} guichets ouverts", agence.getId(), NOM_AGENCE, GUICHETS);
    }
}
