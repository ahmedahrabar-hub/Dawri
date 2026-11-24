package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Transfert d'un ticket vers un autre service de la même agence
 * (le citoyen s'est trompé de file).
 */
public record TransferRequest(

        @NotNull(message = "Le service de destination est obligatoire")
        Long serviceTypeId
) {
}
