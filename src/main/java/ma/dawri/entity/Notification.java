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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(indexes = @Index(columnList = "next_attempt_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(nullable = false, unique = true)
    private PushSubscription subscription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private NotificationStatus status = NotificationStatus.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    public Notification(PushSubscription subscription, Instant maintenant) {
        this.subscription = subscription;
        nextAttemptAt = maintenant;
    }

    public boolean aEnvoyer(Instant maintenant) {
        return nextAttemptAt != null && !nextAttemptAt.isAfter(maintenant);
    }

    public void markSent() {
        attempts++;
        status = NotificationStatus.SENT;
        nextAttemptAt = null;
    }

    public void markFailed(Instant prochaineTentative) {
        attempts++;
        status = prochaineTentative == null ? NotificationStatus.DISCARDED : NotificationStatus.FAILED;
        nextAttemptAt = prochaineTentative;
    }

    public void abandonner() {
        status = NotificationStatus.DISCARDED;
        nextAttemptAt = null;
    }

    public void reprogrammer(Instant maintenant) {
        if (status == NotificationStatus.DISCARDED) {
            status = NotificationStatus.PENDING;
            nextAttemptAt = maintenant;
        }
    }
}
