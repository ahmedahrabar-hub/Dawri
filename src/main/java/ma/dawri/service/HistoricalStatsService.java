package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.HeatmapResponse;
import ma.dawri.dto.HeatmapResponse.WeekdayTraffic;
import ma.dawri.dto.HistoricalStatsResponse;
import ma.dawri.dto.HistoricalStatsResponse.AgentPerformance;
import ma.dawri.dto.HistoricalStatsResponse.Traffic;
import ma.dawri.dto.HistoricalStatsResponse.WaitComparison;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.DailyStat;
import ma.dawri.entity.HourlyStat;
import ma.dawri.entity.Role;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.ActionLogRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.DailyStatRepository;
import ma.dawri.repository.HourlyStatRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static ma.dawri.service.StatsAggregationService.FUSEAU;
import static ma.dawri.service.StatsAggregationService.JOURS_HISTORIQUE;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HistoricalStatsService {
    private static final List<ActionType> ACTIONS = List.of(ActionType.APPEL, ActionType.SERVI, ActionType.ABSENT,
            ActionType.RAPPEL, ActionType.TRANSFERT);

    private final DailyStatRepository jours;
    private final HourlyStatRepository heures;
    private final TicketRepository tickets;
    private final BranchRepository branches;
    private final ServiceTypeRepository services;
    private final ActionLogRepository journal;
    private final UserRepository users;
    private final Clock clock;

    public HistoricalStatsResponse historique(ComptePersonnel responsable, Long branchId, Long serviceId) {
        verifierAgence(responsable, branchId);
        if (serviceId != null && !services.existsByIdAndBranchId(serviceId, branchId)) {
            throw new ResourceNotFoundException("Service introuvable");
        }
        var maintenant = clock.instant().atZone(FUSEAU);
        LocalDate date = maintenant.toLocalDate();
        var plage = lireHistorique(branchId, serviceId, date);
        WeekdayTraffic jourHabituel = plage.carte().weekdays().get(date.getDayOfWeek().getValue() - 1);
        int heure = maintenant.getHour();
        var aujourdHui = tickets.trouverPourStatistiques(branchId, date, date.plusDays(1)).stream()
                .filter(t -> duService(serviceId, t.getServiceId())).toList();
        long ticketsAvant = aujourdHui.stream().filter(t -> t.getCreatedAt().atZone(FUSEAU).getHour() < heure).count();
        Double habituel = jourHabituel.observedDays() == 0 ? null
                : jourHabituel.averageByHour().stream().limit(heure).mapToDouble(Double::doubleValue).sum();
        var trafic = new Traffic(aujourdHui.size(), heure, ticketsAvant, habituel, jourHabituel.observedDays());
        return new HistoricalStatsResponse(date, plage.carte(), trafic, attente(plage.jours()),
                performance(responsable.organizationId(), branchId, date));
    }

    public HeatmapResponse cartePublique(Long branchId, Long serviceId) {
        if (!branches.existsByIdAndActiveTrue(branchId)) throw new ResourceNotFoundException("Agence introuvable");
        if (serviceId != null && !services.existsByIdAndBranchIdAndActiveTrue(serviceId, branchId)) {
            throw new ResourceNotFoundException("Service introuvable");
        }
        return lireHistorique(branchId, serviceId, clock.instant().atZone(FUSEAU).toLocalDate()).carte();
    }

    public void verifierAgence(ComptePersonnel responsable, Long branchId) {
        if (responsable.role() != Role.RESPONSABLE) throw new AccessDeniedException("Accès responsable requis");
        if (!branches.existsByIdAndOrganizationId(branchId, responsable.organizationId())) {
            throw new ResourceNotFoundException("Agence introuvable");
        }
    }

    private Historique lireHistorique(Long branchId, Long serviceId, LocalDate date) {
        LocalDate debut = date.minusDays(JOURS_HISTORIQUE);
        List<DailyStat> statistiques = jours.trouverPeriode(branchId, debut, date).stream()
                .filter(j -> duService(serviceId, j.getServiceType().getId())).toList();
        LocalDate premier = statistiques.stream().filter(j -> j.getTicketCount() > 0).map(DailyStat::getDate)
                .min(LocalDate::compareTo).orElse(null);

        long[][] parJourEtHeure = new long[7][24];
        int[] occurrences = new int[7];
        if (premier != null) {
            premier.datesUntil(date).forEach(j -> occurrences[j.getDayOfWeek().getValue() - 1]++);
            for (HourlyStat ligne : heures.trouverPeriode(branchId, premier, date)) {
                if (duService(serviceId, ligne.getServiceType().getId())) {
                    parJourEtHeure[ligne.getDate().getDayOfWeek().getValue() - 1][ligne.getHour()] += ligne.getTicketCount();
                }
            }
        }
        List<WeekdayTraffic> semaine = IntStream.range(0, 7).mapToObj(i -> new WeekdayTraffic(i + 1, occurrences[i],
                occurrences[i] == 0 ? List.of() : Arrays.stream(parJourEtHeure[i])
                        .mapToDouble(n -> (double) n / occurrences[i]).boxed().toList())).toList();
        return new Historique(new HeatmapResponse(premier, premier == null ? null : date.minusDays(1), semaine), statistiques);
    }

    private static boolean duService(Long filtre, Long service) {
        return filtre == null || filtre.equals(service);
    }

    private WaitComparison attente(List<DailyStat> statistiques) {
        long n = 0;
        long estime = 0;
        long reel = 0;
        for (DailyStat jour : statistiques) {
            n += jour.getWaitSamples();
            estime += jour.getEstimatedWaitTotalSeconds();
            reel += jour.getActualWaitTotalSeconds();
        }
        if (n == 0) return new WaitComparison(0, null, null, null);
        return new WaitComparison(n, (double) estime / n, (double) reel / n, (double) (reel - estime) / n);
    }

    private List<AgentPerformance> performance(Long org, Long branchId, LocalDate date) {
        var actions = journal.compterActionsAgents(org, branchId, Role.AGENT, ACTIONS,
                date.minusDays(JOURS_HISTORIQUE).atStartOfDay(FUSEAU).toInstant(), date.plusDays(1).atStartOfDay(FUSEAU).toInstant());
        Map<Long, String> adresses = new HashMap<>();
        Map<Long, Map<ActionType, Long>> parAgent = new HashMap<>();
        actions.forEach(action -> {
            adresses.putIfAbsent(action.getActorId(), action.getActorEmail());
            parAgent.computeIfAbsent(action.getActorId(), ignore -> new EnumMap<>(ActionType.class))
                    .put(action.getAction(), action.getTotal());
        });
        if (!parAgent.isEmpty()) {
            users.findByOrganizationIdAndIdIn(org, parAgent.keySet())
                    .forEach(user -> adresses.put(user.getId(), user.getEmail()));
        }
        return parAgent.entrySet().stream().map(agent -> {
            var compteurs = agent.getValue();
            return new AgentPerformance(agent.getKey(), adresses.get(agent.getKey()),
                    compteurs.getOrDefault(ActionType.APPEL, 0L), compteurs.getOrDefault(ActionType.SERVI, 0L),
                    compteurs.getOrDefault(ActionType.ABSENT, 0L), compteurs.getOrDefault(ActionType.RAPPEL, 0L),
                    compteurs.getOrDefault(ActionType.TRANSFERT, 0L));
        }).sorted(Comparator.comparing(AgentPerformance::email).thenComparing(AgentPerformance::agentId)).toList();
    }

    private record Historique(HeatmapResponse carte, List<DailyStat> jours) { }
}
