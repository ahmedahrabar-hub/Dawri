package ma.dawri.repository;

import ma.dawri.entity.ActionLog;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

/** Expose uniquement l'ajout et la lecture du journal. */
public interface ActionLogRepository extends Repository<ActionLog, Long> {
    ActionLog save(ActionLog entry);

    @Query("""
            SELECT a.actorId AS actorId, MIN(a.actorEmail) AS actorEmail, a.action AS action, COUNT(a) AS total
            FROM ActionLog a WHERE a.organizationId = :organizationId AND a.branchId = :branchId
              AND a.actorRole = :role AND a.targetType = 'TICKET' AND a.action IN :actions
              AND a.occurredAt >= :debut AND a.occurredAt < :fin
            GROUP BY a.actorId, a.action
            """)
    List<AgentActionCount> compterActionsAgents(Long organizationId, Long branchId, Role role,
            Collection<ActionType> actions, Instant debut, Instant fin);

    interface AgentActionCount {
        Long getActorId();
        String getActorEmail();
        ActionType getAction();
        long getTotal();
    }

    @Query("""
            SELECT a FROM ActionLog a WHERE a.organizationId = :organizationId
              AND (:branchId IS NULL OR a.branchId = :branchId)
              AND (:actorId IS NULL OR a.actorId = :actorId)
              AND (:action IS NULL OR a.action = :action)
              AND (:from IS NULL OR a.occurredAt >= :from)
              AND (:until IS NULL OR a.occurredAt < :until)
            ORDER BY a.occurredAt DESC, a.id DESC
            """)
    Page<ActionLog> rechercher(@Param("organizationId") Long organizationId,
                              @Param("branchId") Long branchId, @Param("actorId") Long actorId,
                              @Param("action") ActionType action, @Param("from") Instant from,
                              @Param("until") Instant until, Pageable pageable);
}
