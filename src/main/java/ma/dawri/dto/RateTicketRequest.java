package ma.dawri.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RateTicketRequest(
        @NotNull @Min(1) @Max(5) @Digits(integer = 1, fraction = 0) BigDecimal rating
) { }
