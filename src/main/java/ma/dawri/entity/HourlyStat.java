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
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"service_type_id", "stat_date", "stat_hour"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HourlyStat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_type_id", nullable = false)
    private ServiceType serviceType;

    @Column(name = "stat_date", nullable = false)
    private LocalDate date;

    @Column(name = "stat_hour", nullable = false)
    private int hour;

    @Setter
    private long ticketCount;

    public HourlyStat(ServiceType serviceType, LocalDate date, int hour) {
        this.serviceType = serviceType;
        this.date = date;
        this.hour = hour;
    }
}
