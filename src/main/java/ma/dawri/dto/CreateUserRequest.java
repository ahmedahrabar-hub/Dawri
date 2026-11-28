package ma.dawri.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.dawri.entity.Role;

public record CreateUserRequest(
        @NotBlank(message = "L'adresse e-mail est obligatoire")
        @Email(message = "Adresse e-mail invalide")
        @Size(max = 254, message = "Adresse e-mail trop longue")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères")
        String password,

        @NotNull(message = "Le rôle est obligatoire")
        Role role,

        Boolean active
) {
    public CreateUserRequest(String email, String password, Role role) {
        this(email, password, role, null);
    }
}
