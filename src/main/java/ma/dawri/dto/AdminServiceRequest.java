package ma.dawri.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AdminServiceRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Pattern(regexp = "[A-Z]") String prefix,
        @NotNull @Positive Integer avgServiceSeconds,
        @NotNull Boolean active
) { }
