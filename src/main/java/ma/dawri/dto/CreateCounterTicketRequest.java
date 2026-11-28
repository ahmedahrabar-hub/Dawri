package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;
import ma.dawri.entity.Priority;

public record CreateCounterTicketRequest(@NotNull(message = "Le service est obligatoire") Long serviceTypeId,
                                         Priority priority) { }
