package ma.dawri.dto;

import java.time.Instant;

public record AppointmentSlotResponse(Instant startsAt, Instant endsAt) { }
