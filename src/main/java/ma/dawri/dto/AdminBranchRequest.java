package ma.dawri.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record AdminBranchRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 255) String address,
        @NotNull LocalTime openingTime,
        @NotNull LocalTime closingTime,
        @NotNull Boolean active
) { }
