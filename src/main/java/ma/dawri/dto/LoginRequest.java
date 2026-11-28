package ma.dawri.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "L'adresse e-mail est obligatoire")
        @Email(message = "Adresse e-mail invalide")
        @Size(max = 254, message = "Adresse e-mail trop longue")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(max = 72, message = "Mot de passe trop long")
        String password
) {
}
