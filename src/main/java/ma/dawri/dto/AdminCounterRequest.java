package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.Set;

public record AdminCounterRequest(
        @Positive int number,
        @NotNull Set<@NotNull @Positive Long> serviceIds,
        @NotNull Boolean active
) { }
