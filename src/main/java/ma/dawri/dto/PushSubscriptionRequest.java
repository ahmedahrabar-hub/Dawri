package ma.dawri.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PushSubscriptionRequest(@NotBlank @Size(max = 2048) String endpoint,
                                      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{87}=?") String p256dh,
                                      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{22}(==)?") String auth,
                                      @NotBlank @Pattern(regexp = "fr|ar") String language) {
}
