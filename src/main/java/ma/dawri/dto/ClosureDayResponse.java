package ma.dawri.dto;

import java.time.LocalDate;

public record ClosureDayResponse(LocalDate date, boolean active) { }
