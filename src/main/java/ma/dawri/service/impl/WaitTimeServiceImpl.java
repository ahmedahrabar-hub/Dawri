package ma.dawri.service.impl;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.WaitEstimate;
import ma.dawri.entity.CounterStatus;
import ma.dawri.entity.ServiceType;
import ma.dawri.repository.CounterRepository;
import ma.dawri.service.WaitTimeService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WaitTimeServiceImpl implements WaitTimeService {

    private final CounterRepository counterRepository;

    @Override
    public WaitEstimate estimer(ServiceType service, int position) {
        return calculer(position, guichetsOuverts(service.getId()), service.getAvgServiceSeconds());
    }

    @Override
    public List<WaitEstimate> estimerFile(ServiceType service, int taille) {
        long ouverts = guichetsOuverts(service.getId());   // une seule requête pour toute la file
        List<WaitEstimate> estimations = new ArrayList<>(taille);
        for (int position = 0; position < taille; position++) {
            estimations.add(calculer(position, ouverts, service.getAvgServiceSeconds()));
        }
        return estimations;
    }

    @Override
    public long guichetsOuverts(Long serviceTypeId) {
        return counterRepository.countByServiceAndStatus(serviceTypeId, CounterStatus.OPEN);
    }

    /**
     * La formule, isolée et sans base de données : testable directement (WaitTimeServiceImplTest).
     * Exemple de la fiche : 8 personnes devant, 2 guichets, 4 min → (8 ÷ 2) × 4 + 4 ÷ 2 = 18 min.
     */
    static WaitEstimate calculer(int personnesDevant, long guichetsOuverts, double moyenneSecondes) {
        if (guichetsOuverts <= 0) {
            return WaitEstimate.SERVICE_FERME;
        }
        double secondes = ((double) personnesDevant / guichetsOuverts) * moyenneSecondes + moyenneSecondes / 2;
        int arrondi = (int) Math.round(secondes);
        return new WaitEstimate(arrondi, libelle(arrondi));
    }

    /** Fourchette de 5 minutes : « moins de 5 min », « environ 15 à 20 min »… */
    static String libelle(int secondes) {
        int minutes = secondes / 60;
        if (minutes < 5) {
            return "moins de 5 min";
        }
        int bas = (minutes / 5) * 5;
        return "environ " + bas + " à " + (bas + 5) + " min";
    }
}
