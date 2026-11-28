package ma.dawri.dto;

import ma.dawri.entity.Agent;
import ma.dawri.entity.Role;
import ma.dawri.entity.User;
import java.time.Instant;

public record AdminUserResponse(Long id, String email, Role role, boolean active, Instant lockedUntil, Long counterId) {
    public static AdminUserResponse of(User user) {
        Long counterId = user instanceof Agent agent && agent.getCounter() != null ? agent.getCounter().getId() : null;
        return new AdminUserResponse(user.getId(), user.getEmail(), user.getRole(), user.isActive(),
                user.getBloqueJusquAu(), counterId);
    }
}
