package ma.dawri.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.entity.Branch;
import ma.dawri.repository.BranchRepository;
import ma.dawri.service.TicketService;
import ma.dawri.service.AppointmentService;
import ma.dawri.service.PhoneRetentionService;
import ma.dawri.service.StatsAggregationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Ce que le serveur fait seul, sans clic d'un agent.
 *
 * - Absences automatiques, chaque minute : un ticket appelé depuis plus de 5 minutes sans réponse passe à
 *   « absent » ; son guichet est libéré et l'écran de la salle est mis à jour.
 * - Clôture de la journée, toutes les 5 minutes : après la fermeture de l'agence, les tickets jamais appelés
 *   passent à « expiré » ; ceux des jours précédents aussi.
 *
 * Désactivable par la propriété dawri.taches-planifiees.actives=false (c'est le cas pendant les tests,
 * qui appellent directement les méthodes du service avec l'heure de leur choix).
 */
@Slf4j
@Component
@EnableScheduling
@ConditionalOnProperty(name = "dawri.taches-planifiees.actives", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class TachesPlanifiees {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final TicketService ticketService;
    private final BranchRepository branchRepository;
    private final AppointmentService appointmentService;
    private final StatsAggregationService statistiques;
    private final PhoneRetentionService conservationTelephones;

    @Scheduled(initialDelay = 30_000, fixedDelay = 3_600_000)
    public void purgerTelephonesCitoyens() {
        int purges = conservationTelephones.purger();
        if (purges > 0) log.info("Numéros de téléphone effacés des tickets et rendez-vous : {}", purges);
    }

    @Scheduled(initialDelay = 15_000)
    @Scheduled(cron = "0 15 1 * * *", zone = "Africa/Casablanca")
    public void agregerStatistiques() {
        LocalDate aujourdHui = LocalDate.now(FUSEAU);
        LocalDate debut = aujourdHui.minusDays(StatsAggregationService.JOURS_HISTORIQUE);
        for (Branch agence : branchRepository.findAll()) {
            try {
                statistiques.agreger(agence.getId(), debut, aujourdHui);
            } catch (RuntimeException e) {
                log.error("Échec de l'agrégation des statistiques de l'agence {}", agence.getId(), e);
            }
        }
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void absencesRendezVous() {
        appointmentService.marquerAbsences();
    }

    /** Délai sans réponse après l'appel avant de marquer le citoyen absent. */
    @Value("${dawri.absence-minutes:5}")
    private long absenceMinutes;

    /** false en développement : on ne clôture alors que les jours passés, pas la journée en cours. */
    @Value("${dawri.controle-horaires:true}")
    private boolean controleHoraires;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void absencesAutomatiques() {
        Instant limite = Instant.now().minus(Duration.ofMinutes(absenceMinutes));
        ticketService.marquerAbsencesAutomatiques(limite);
    }

    @Scheduled(cron = "0 */5 * * * *", zone = "Africa/Casablanca")
    public void clotureDeLaJournee() {
        LocalDate aujourdHui = LocalDate.now(FUSEAU);
        LocalTime maintenant = LocalTime.now(FUSEAU);
        for (Branch agence : branchRepository.findByActiveTrue()) {
            boolean fermeePourAujourdHui = controleHoraires && !maintenant.isBefore(agence.getClosingTime());
            LocalDate jusquAu = fermeePourAujourdHui ? aujourdHui : aujourdHui.minusDays(1);
            ticketService.cloturerJournee(agence.getId(), jusquAu);
        }
    }
}
