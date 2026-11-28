package ma.dawri.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.Instant;

/** Compte du personnel, rattaché à une organisation. */
@Entity
@Table(name = "staff_user")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "role")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class User {

    private static final int MAX_ECHECS = 5;
    private static final Duration DUREE_BLOCAGE = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(nullable = false, length = 60)
    private String passwordHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(nullable = false)
    private Organization organization;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private int echecsConnexion;

    private Instant bloqueJusquAu;

    @Column(nullable = false)
    private int versionJeton;

    protected User(String email, String passwordHash, Organization organization) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.organization = organization;
    }

    public abstract Role getRole();

    public void modifierCompte(String email, boolean active) {
        this.email = email;
        this.active = active;
        versionJeton++;
    }

    public boolean estBloque(Instant maintenant) {
        return bloqueJusquAu != null && maintenant.isBefore(bloqueJusquAu);
    }

    public void enregistrerEchec(Instant maintenant) {
        if (estBloque(maintenant)) {
            return;
        }
        if (bloqueJusquAu != null) {
            debloquer();
        }
        if (++echecsConnexion >= MAX_ECHECS) {
            bloqueJusquAu = maintenant.plus(DUREE_BLOCAGE);
        }
    }

    public void debloquer() {
        echecsConnexion = 0;
        bloqueJusquAu = null;
    }

    public void changerMotDePasse(String nouveauHash) {
        passwordHash = nouveauHash;
        versionJeton++;
        debloquer();
    }
}
