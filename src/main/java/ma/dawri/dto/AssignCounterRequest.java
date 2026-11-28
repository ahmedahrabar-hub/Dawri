package ma.dawri.dto;

import jakarta.validation.constraints.Positive;

/** null libère l'affectation actuelle. */
public record AssignCounterRequest(@Positive Long counterId) { }
