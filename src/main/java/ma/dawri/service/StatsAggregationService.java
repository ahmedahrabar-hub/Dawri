package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.entity.DailyStat;
import ma.dawri.entity.HourlyStat;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.DailyStatRepository;
import ma.dawri.repository.HourlyStatRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.repository.TicketRepository.StatTicket;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;

@Service
@RequiredArgsConstructor
public class StatsAggregationService {
    public static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");
    public static final int JOURS_HISTORIQUE = 56;

    private final BranchRepository branches;
    private final ServiceTypeRepository services;
    private final TicketRepository tickets;
    private final DailyStatRepository jours;
    private final HourlyStatRepository heures;

    @Transactional
    public void agreger(Long branchId, LocalDate debut, LocalDate fin) {
        // Sérialise les recalculs d'une agence sans bloquer les files des autres agences.
        if (branches.findByIdForUpdate(branchId).isEmpty()) return;
        var calculs = new HashMap<JourService, Totaux>();
        for (StatTicket ticket : tickets.trouverPourStatistiques(branchId, debut, fin)) {
            var prise = ticket.getCreatedAt().atZone(FUSEAU);
            var cle = new JourService(ticket.getServiceId(), prise.toLocalDate());
            calculs.computeIfAbsent(cle, ignore -> new Totaux()).ajouter(ticket, prise.getHour());
        }

        var joursExistants = new HashMap<JourService, DailyStat>();
        for (DailyStat jour : jours.trouverPeriode(branchId, debut, fin)) {
            var cle = new JourService(jour.getServiceType().getId(), jour.getDate());
            joursExistants.put(cle, jour);
            // Un transfert peut vider un total déjà enregistré. La ligne reste en base.
            if (!calculs.containsKey(cle)) jour.actualiser(0, 0, 0, 0);
        }
        var heuresExistantes = new HashMap<JourService, HourlyStat[]>();
        for (HourlyStat heure : heures.trouverPeriode(branchId, debut, fin)) {
            var cle = new JourService(heure.getServiceType().getId(), heure.getDate());
            heuresExistantes.computeIfAbsent(cle, ignore -> new HourlyStat[24])[heure.getHour()] = heure;
            if (!calculs.containsKey(cle)) heure.setTicketCount(0);
        }

        calculs.forEach((cle, total) -> {
            var service = services.getReferenceById(cle.serviceId());
            var jour = joursExistants.get(cle);
            if (jour == null) {
                jour = new DailyStat(service, cle.date());
                jour.actualiser(total.tickets, total.echantillon, total.estimation, total.attente);
                jours.save(jour);
            } else {
                jour.actualiser(total.tickets, total.echantillon, total.estimation, total.attente);
            }
            var horaires = heuresExistantes.getOrDefault(cle, new HourlyStat[24]);
            for (int heure = 0; heure < total.parHeure.length; heure++) {
                HourlyStat ligne = horaires[heure];
                long nombre = total.parHeure[heure];
                if (ligne != null) ligne.setTicketCount(nombre);
                else if (nombre > 0) {
                    ligne = new HourlyStat(service, cle.date(), heure);
                    ligne.setTicketCount(nombre);
                    heures.save(ligne);
                }
            }
        });
    }

    private record JourService(Long serviceId, LocalDate date) { }

    private static class Totaux {
        final long[] parHeure = new long[24];
        long tickets;
        long echantillon;
        long estimation;
        long attente;

        void ajouter(StatTicket ticket, int heure) {
            tickets++;
            parHeure[heure]++;
            Integer estime = ticket.getEstimatedWaitSeconds();
            var appel = ticket.getCalledAt();
            if (estime != null && estime >= 0 && appel != null && !appel.isBefore(ticket.getCreatedAt())) {
                echantillon++;
                estimation += estime;
                attente += Duration.between(ticket.getCreatedAt(), appel).getSeconds();
            }
        }
    }
}
