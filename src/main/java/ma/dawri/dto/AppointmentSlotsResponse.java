package ma.dawri.dto;

import java.time.LocalDate;
import java.util.List;

public record AppointmentSlotsResponse(LocalDate firstDate, LocalDate lastDate, List<AppointmentSlotResponse> slots,
                                      boolean closedForDate) { }
