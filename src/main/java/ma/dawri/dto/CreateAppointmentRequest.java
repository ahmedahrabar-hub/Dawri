package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;

public record CreateAppointmentRequest(
        @NotNull Long serviceTypeId,
        @NotNull Instant startsAt,
        @Pattern(regexp = "^0[5-7]\\d{8}$", message = "Numéro de téléphone invalide") String phone
) { }
