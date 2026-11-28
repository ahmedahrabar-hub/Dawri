package ma.dawri.dto;

import ma.dawri.entity.Role;
import ma.dawri.entity.User;

public record ComptePersonnel(Long id, String email, Role role, Long organizationId) {

    public static ComptePersonnel of(User user) {
        return new ComptePersonnel(user.getId(), user.getEmail(), user.getRole(), user.getOrganization().getId());
    }
}
