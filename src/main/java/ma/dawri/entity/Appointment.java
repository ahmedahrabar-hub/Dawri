package ma.dawri.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import ma.dawri.exception.BusinessRuleException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "appointment", indexes = {
        @Index(columnList = "status,starts_at"), @Index(columnList = "service_type_id,starts_at")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Appointment {
    public static final Duration DELAI_ANNULATION = Duration.ofHours(1);
    public static final Duration AVANCE_POINTAGE = Duration.ofMinutes(15);
    public static final Duration RETARD_MAXIMUM = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(nullable = false)
    private ServiceType serviceType;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private Instant endsAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false, unique = true, length = 64)
    private String accessToken;

    /** Une annulation libère la clé tout en conservant le rendez-vous. */
    @Column(unique = true, length = 100)
    private String slotKey;

    /** Après la création, seule la purge modifie cette colonne. */
    @Column(length = 20, updatable = false)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private AppointmentStatus status = AppointmentStatus.BOOKED;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(unique = true)
    private Ticket ticket;

    public Appointment(ServiceType service, Instant startsAt, Instant endsAt, String phone,
                       String accessToken, Instant maintenant) {
        this.serviceType = service;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.phone = phone;
        this.accessToken = accessToken;
        this.createdAt = maintenant;
        this.slotKey = cleDuCreneau(service.getId(), startsAt);
    }

    public static String cleDuCreneau(Long serviceId, Instant startsAt) {
        return serviceId + "/" + startsAt;
    }

    public boolean peutAnnuler(Instant maintenant) {
        return status == AppointmentStatus.BOOKED && !maintenant.isAfter(startsAt.minus(DELAI_ANNULATION));
    }

    public void annuler(Instant maintenant) {
        if (status == AppointmentStatus.CANCELLED) return;
        if (!peutAnnuler(maintenant)) {
            throw new BusinessRuleException("Annulation possible jusqu'à une heure avant le rendez-vous");
        }
        status = AppointmentStatus.CANCELLED;
        slotKey = null;
    }

    public void verifierPointage(Instant maintenant) {
        if (status != AppointmentStatus.BOOKED) {
            throw new BusinessRuleException("Ce rendez-vous ne peut plus être pointé");
        }
        if (maintenant.isBefore(startsAt.minus(AVANCE_POINTAGE))) {
            throw new BusinessRuleException("Le pointage ouvre 15 minutes avant le rendez-vous");
        }
        if (!maintenant.isBefore(startsAt.plus(RETARD_MAXIMUM))) {
            throw new BusinessRuleException("Le délai de pointage de 15 minutes est dépassé");
        }
    }

    public void pointer(Ticket ticket, Instant maintenant) {
        verifierPointage(maintenant);
        this.ticket = Objects.requireNonNull(ticket);
        status = AppointmentStatus.CHECKED_IN;
    }

    public boolean marquerAbsent(Instant maintenant) {
        if (status != AppointmentStatus.BOOKED || maintenant.isBefore(startsAt.plus(RETARD_MAXIMUM))) return false;
        status = AppointmentStatus.NO_SHOW;
        return true;
    }
}
