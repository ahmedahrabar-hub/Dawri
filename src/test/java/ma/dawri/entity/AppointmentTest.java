package ma.dawri.entity;

import ma.dawri.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppointmentTest {
    private static final Instant DEBUT = Instant.parse("2026-12-01T09:00:00Z");

    private Appointment rendezVous() {
        ServiceType service = new ServiceType();
        service.setId(1L);
        return new Appointment(service, DEBUT, DEBUT.plusSeconds(900), null, "jeton-test", DEBUT.minusSeconds(7200));
    }

    @Test
    void annulationAutoriseeAUneHeureEtRefuseeApresLaLimite() {
        Appointment appointment = rendezVous();
        assertThatThrownBy(() -> appointment.annuler(DEBUT.minusSeconds(3599))).isInstanceOf(BusinessRuleException.class);
        appointment.annuler(DEBUT.minus(Duration.ofHours(1)));
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(appointment.getSlotKey()).isNull();
        appointment.annuler(DEBUT);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
    }

    @Test
    void lePointageOuvreQuinzeMinutesAvantEtFermeAQuinzeMinutesDeRetard() {
        Appointment appointment = rendezVous();
        assertThatThrownBy(() -> appointment.verifierPointage(DEBUT.minusSeconds(901))).isInstanceOf(BusinessRuleException.class);
        appointment.verifierPointage(DEBUT.minusSeconds(900));
        appointment.verifierPointage(DEBUT.plusSeconds(899));
        assertThatThrownBy(() -> appointment.verifierPointage(DEBUT.plusSeconds(900))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void absenceAutomatiqueUniquementPourUneReservationNonPointee() {
        Appointment appointment = rendezVous();
        assertThat(appointment.marquerAbsent(DEBUT.plusSeconds(899))).isFalse();
        assertThat(appointment.marquerAbsent(DEBUT.plusSeconds(900))).isTrue();
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.NO_SHOW);
        assertThat(appointment.marquerAbsent(DEBUT.plusSeconds(901))).isFalse();
        assertThatThrownBy(() -> appointment.verifierPointage(DEBUT.plusSeconds(901))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void lePointageConserveLaReservationEtEmpecheLAbsenceAutomatique() {
        Appointment appointment = rendezVous();
        appointment.pointer(new Ticket(), DEBUT);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CHECKED_IN);
        assertThat(appointment.getSlotKey()).isNotNull();
        assertThat(appointment.peutAnnuler(DEBUT)).isFalse();
        assertThat(appointment.marquerAbsent(DEBUT.plusSeconds(900))).isFalse();
    }

    @Test
    void unRendezVousAnnuleNestNiPointeNiMarqueAbsent() {
        Appointment appointment = rendezVous();
        appointment.annuler(DEBUT.minusSeconds(3600));
        assertThatThrownBy(() -> appointment.verifierPointage(DEBUT)).isInstanceOf(BusinessRuleException.class);
        assertThat(appointment.marquerAbsent(DEBUT.plusSeconds(900))).isFalse();
    }
}
