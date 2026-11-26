package ma.dawri.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/**
 * Guichet d'une agence. Il traite un ou plusieurs services
 * et ne peut appeler un ticket que lorsqu'il est ouvert.
 */
@Entity
@Table(name = "counter",
        uniqueConstraints = @UniqueConstraint(columnNames = {"branch_id", "number"}))
@Getter
@Setter
@NoArgsConstructor
public class Counter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CounterStatus status = CounterStatus.CLOSED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "counter_service",
            joinColumns = @JoinColumn(name = "counter_id"),
            inverseJoinColumns = @JoinColumn(name = "service_type_id"))
    private Set<ServiceType> services = new HashSet<>();

    public Counter(int number, Branch branch) {
        this.number = number;
        this.branch = branch;
    }


    public void open() {
        status = CounterStatus.OPEN;
    }


    public void pause() {
        if (status != CounterStatus.OPEN) {
            throw new IllegalStateException("Seul un guichet ouvert peut être mis en pause");
        }
        status = CounterStatus.PAUSED;
    }


    public void close() {
        status = CounterStatus.CLOSED;
    }

    /** Ajoute un service traité par ce guichet. */
    public void addService(ServiceType service) {
        services.add(service);
    }

    /** Ce guichet traite-t-il ce service ? */
    public boolean traite(ServiceType service) {
        return services.contains(service);
    }
}
