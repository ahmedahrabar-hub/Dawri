package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;

public record ClosureDayRequest(@NotNull Boolean active) { }
