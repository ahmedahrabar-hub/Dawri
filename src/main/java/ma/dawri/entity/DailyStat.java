package ma.dawri.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"service_type_id", "stat_date"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyStat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_type_id", nullable = false)
    private ServiceType serviceType;

    @Column(name = "stat_date", nullable = false)
    private LocalDate date;

    private long ticketCount;
    private long waitSamples;
    private long estimatedWaitTotalSeconds;
    private long actualWaitTotalSeconds;

    public DailyStat(ServiceType serviceType, LocalDate date) {
        this.serviceType = serviceType;
        this.date = date;
    }

    public void actualiser(long tickets, long echantillon, long estimation, long attente) {
        ticketCount = tickets;
        waitSamples = echantillon;
        estimatedWaitTotalSeconds = estimation;
        actualWaitTotalSeconds = attente;
    }
}
