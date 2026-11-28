package ma.dawri.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PreRemove;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import ma.dawri.dto.ComptePersonnel;
import org.hibernate.annotations.Immutable;
import java.time.Instant;

/** Instantané historique, sans dépendance au cycle de vie du compte ou de la cible. */
@Entity
@Table(name = "action_log", indexes = @Index(columnList = "organization_id,occurred_at,id"))
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(nullable = false, updatable = false)
    private Long actorId;

    @Column(nullable = false, updatable = false, length = 254)
    private String actorEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Role actorRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private ActionType action;

    @Column(nullable = false, updatable = false, length = 20)
    private String targetType;

    @Column(nullable = false, updatable = false)
    private Long targetId;

    @Column(updatable = false)
    private Long branchId;

    @Column(updatable = false, length = 255)
    private String details;

    public ActionLog(Instant occurredAt, ComptePersonnel actor, ActionType action,
                     String targetType, Long targetId, Long branchId, String details) {
        this.occurredAt = occurredAt;
        this.organizationId = actor.organizationId();
        this.actorId = actor.id();
        this.actorEmail = actor.email();
        this.actorRole = actor.role();
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.branchId = branchId;
        this.details = details;
    }

    @PreRemove
    void refuserSuppression() {
        throw new IllegalStateException("Le journal des actions est conservé");
    }
}
