package ma.dawri.service;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketSource;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.DailyStatRepository;
import ma.dawri.repository.HourlyStatRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static ma.dawri.service.StatsAggregationService.FUSEAU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class HistoricalStatsPersistenceTest {
    private static final LocalDate LUNDI = LocalDate.parse("2026-11-30");
    private static final Instant MAINTENANT = LUNDI.atTime(11, 30).atZone(FUSEAU).toInstant();

    @Autowired private StatsAggregationService agregation;
    @Autowired private HistoricalStatsService stats;
    @Autowired private ActionLogService journal;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private TicketRepository tickets;
    @Autowired private OrganizationRepository organisations;
    @Autowired private DailyStatRepository jours;
    @Autowired private HourlyStatRepository heures;
    @Autowired private PlatformTransactionManager transactions;
    @MockitoBean private Clock clock;

    @BeforeEach
    void preparer() {
        when(clock.instant()).thenReturn(MAINTENANT);
    }

    @Test
    void lagregationRejoueeConserveLesLignesEtCorrigeUnTransfert() {
        var agence = agence();
        var premier = service(agence, "A");
        var second = service(agence, "B");
        var date = LUNDI.minusDays(1);
        var ticket = ticket(premier, date.atTime(0, 20).atZone(FUSEAU).toInstant(), 20, 45);
        agregation.agreger(agence.getId(), date, LUNDI);
        var jour = jours.trouverPeriode(agence.getId(), date, LUNDI).getFirst();
        var heure = heures.trouverPeriode(agence.getId(), date, LUNDI).getFirst();
        assertThat(heure.getHour()).isZero();
        assertThat(jour.getTicketCount()).isEqualTo(1);
        assertThat(jour.getWaitSamples()).isEqualTo(1);
        assertThat(jour.getActualWaitTotalSeconds()).isEqualTo(45);

        agregation.agreger(agence.getId(), date, LUNDI);
        assertThat(jours.trouverPeriode(agence.getId(), date, LUNDI)).extracting("id").containsExactly(jour.getId());
        assertThat(heures.trouverPeriode(agence.getId(), date, LUNDI)).extracting("id").containsExactly(heure.getId());

        ticket.transferTo(second);
        tickets.save(ticket);
        agregation.agreger(agence.getId(), date, LUNDI);
        assertThat(heures.trouverPeriode(agence.getId(), date, LUNDI)).extracting("ticketCount").containsExactlyInAnyOrder(0L, 1L);
        assertThat(jours.trouverPeriode(agence.getId(), date, LUNDI)).extracting("waitSamples").containsExactlyInAnyOrder(0L, 0L);
        assertThat(stats.cartePublique(agence.getId(), premier.getId()).firstDate()).isNull();
        assertThat(stats.cartePublique(agence.getId(), second.getId()).firstDate()).isEqualTo(date);
    }

    @Test
    void laComparaisonUtiliseLeMemeJourLesMemesHeuresEtLesMemesTickets() {
        var agence = agence();
        var prestation = service(agence, "A");
        var autre = service(agence, "B");
        LocalDate deuxSemaines = LUNDI.minusWeeks(2);
        ticket(prestation, deuxSemaines.atTime(10, 5).atZone(FUSEAU).toInstant(), 30, 90);
        ticket(prestation, deuxSemaines.atTime(11, 5).atZone(FUSEAU).toInstant(), 60, 30);
        ticket(prestation, deuxSemaines.plusDays(1).atTime(10, 5).atZone(FUSEAU).toInstant(), null, 180);
        ticket(autre, LUNDI.minusWeeks(1).atTime(10, 5).atZone(FUSEAU).toInstant(), 100, 120);
        ticket(prestation, LUNDI.atTime(10, 5).atZone(FUSEAU).toInstant(), 60, null);
        ticket(prestation, LUNDI.atTime(11, 10).atZone(FUSEAU).toInstant(), 60, null);
        agregation.agreger(agence.getId(), LUNDI.minusDays(56), LUNDI);

        var resultat = stats.historique(compte(agence, Role.RESPONSABLE, 7L), agence.getId(), prestation.getId());
        assertThat(resultat.traffic().ticketsToday()).isEqualTo(2);
        assertThat(resultat.traffic().todayAtCutoff()).isEqualTo(1);
        assertThat(resultat.traffic().usualAtCutoff()).isEqualTo(0.5);
        assertThat(resultat.traffic().observedDays()).isEqualTo(2);
        assertThat(resultat.waitComparison().samples()).isEqualTo(2);
        assertThat(resultat.waitComparison().estimatedSeconds()).isEqualTo(45);
        assertThat(resultat.waitComparison().actualSeconds()).isEqualTo(60);
        assertThat(resultat.waitComparison().differenceSeconds()).isEqualTo(15);
        var lundi = resultat.heatmap().weekdays().getFirst();
        assertThat(lundi.averageByHour()).hasSize(24);
        assertThat(lundi.averageByHour().get(11)).isEqualTo(0.5);
        assertThat(stats.cartePublique(agence.getId(), null).weekdays().getFirst().averageByHour().get(10)).isEqualTo(1.0);
    }

    @Test
    void laPerformanceCompteLesActionsReellesDansLePerimetreDuResponsable() {
        var agence = agence();
        var etrangere = agence();
        var agent = compte(agence, Role.AGENT, 40L);
        var etranger = compte(etrangere, Role.AGENT, 41L);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            journal.enregistrer(agent, ActionType.APPEL, "TICKET", 1L, agence.getId(), null);
            journal.enregistrer(agent, ActionType.SERVI, "TICKET", 1L, agence.getId(), null);
            journal.enregistrer(agent, ActionType.RAPPEL, "TICKET", 1L, agence.getId(), null);
            journal.enregistrer(agent, ActionType.SERVI, "TICKET", 2L, etrangere.getId(), null);
            journal.enregistrer(etranger, ActionType.ABSENT, "TICKET", 2L, agence.getId(), null);
            journal.enregistrer(agent, ActionType.FERMETURE, "GUICHET", 1L, agence.getId(), null);
        });
        var resultat = stats.historique(compte(agence, Role.RESPONSABLE, 9L), agence.getId(), null);
        assertThat(resultat.agents()).singleElement().satisfies(a -> {
            assertThat(a.agentId()).isEqualTo(40L);
            assertThat(a.calls()).isEqualTo(1);
            assertThat(a.served()).isEqualTo(1);
            assertThat(a.recalls()).isEqualTo(1);
            assertThat(a.noShows()).isZero();
        });
        assertThatThrownBy(() -> stats.historique(compte(etrangere, Role.RESPONSABLE, 10L), agence.getId(), null))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(stats.cartePublique(agence.getId(), null).weekdays()).hasSize(7)
                .allMatch(j -> j.observedDays() == 0);
    }

    private Branch agence() {
        var org = organisations.save(new Organization("Statistiques " + UUID.randomUUID()));
        return branches.save(new Branch("Agence statistiques", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), org));
    }

    private ServiceType service(Branch agence, String prefixe) {
        return services.save(new ServiceType("Service " + prefixe, prefixe, 180, agence));
    }

    private Ticket ticket(ServiceType service, Instant prise, Integer estime, Integer attente) {
        String uuid = UUID.randomUUID().toString();
        var ticket = new Ticket(uuid.substring(0, 8), service, Priority.NORMAL, TicketSource.EN_LIGNE, null, uuid);
        ReflectionTestUtils.setField(ticket, "createdAt", prise);
        ticket.setEstimatedWaitSeconds(estime);
        if (attente != null) ReflectionTestUtils.setField(ticket, "calledAt", prise.plusSeconds(attente));
        return tickets.save(ticket);
    }

    private ComptePersonnel compte(Branch agence, Role role, Long id) {
        return new ComptePersonnel(id, "compte-" + id + "@dawri.test", role, agence.getOrganization().getId());
    }
}
