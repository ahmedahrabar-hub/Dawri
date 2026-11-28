package ma.dawri.dto;

import ma.dawri.entity.ActionLog;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Role;
import java.time.Instant;

public record ActionLogResponse(Long id, Instant occurredAt, Long actorId, String actorEmail,
                                Role actorRole, ActionType action, String targetType, Long targetId,
                                Long branchId, String details) {
    public static ActionLogResponse of(ActionLog log) {
        return new ActionLogResponse(log.getId(), log.getOccurredAt(), log.getActorId(), log.getActorEmail(),
                log.getActorRole(), log.getAction(), log.getTargetType(), log.getTargetId(), log.getBranchId(), log.getDetails());
    }
}
