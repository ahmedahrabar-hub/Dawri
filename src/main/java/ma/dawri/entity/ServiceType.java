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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Service proposé par une agence (ex. « Carte nationale », préfixe « A »).
 * Porte la durée moyenne de service utilisée pour estimer l'attente.
 */
@Entity
@Table(name = "service_type",
        uniqueConstraints = @UniqueConstraint(columnNames = {"branch_id", "prefix"}))
@Getter
@Setter
@NoArgsConstructor
public class ServiceType {

    /** Poids de la dernière durée dans la moyenne mobile. */
    private static final double ALPHA = 0.2;

    /** Une durée plus de 3 fois supérieure à la moyenne est ignorée. */
    private static final double SEUIL_ABERRANT = 3.0;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 5)
    private String prefix;

    @Column(nullable = false)
    private double avgServiceSeconds = 300; // 5 minutes par défaut

    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    public ServiceType(String name, String prefix, double avgServiceSeconds, Branch branch) {
        this.name = name;
        this.prefix = prefix;
        this.avgServiceSeconds = avgServiceSeconds;
        this.branch = branch;
    }

    /**
     * Met à jour la durée moyenne après un ticket servi (moyenne mobile exponentielle).
     * Les durées nulles, négatives ou aberrantes sont ignorées.
     */
    public void updateAverage(long seconds) {
        if (seconds <= 0 || seconds > SEUIL_ABERRANT * avgServiceSeconds) {
            return;
        }
        avgServiceSeconds = ALPHA * seconds + (1 - ALPHA) * avgServiceSeconds;
    }
}