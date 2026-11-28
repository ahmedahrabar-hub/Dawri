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

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"ticket_id", "endpoint_hash"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PushSubscription {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @Column(nullable = false, length = 2048)
    private String endpoint;

    @Column(name = "endpoint_hash", nullable = false, length = 64)
    private String endpointHash;

    @Column(nullable = false, length = 88)
    private String p256dh;

    @Column(nullable = false, length = 24)
    private String auth;

    @Column(nullable = false, length = 2)
    private String language;

    @Column(nullable = false)
    private boolean active;

    public PushSubscription(Ticket ticket, String endpoint, String endpointHash, String p256dh, String auth,
                            String language) {
        this.ticket = ticket;
        this.endpoint = endpoint;
        this.endpointHash = endpointHash;
        activer(p256dh, auth, language);
    }

    public void activer(String p256dh, String auth, String language) {
        this.p256dh = p256dh;
        this.auth = auth;
        this.language = language;
        this.active = true;
    }

    public void desactiver() {
        active = false;
    }
}
