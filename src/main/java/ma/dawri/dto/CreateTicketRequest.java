package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import ma.dawri.entity.Priority;

/**
 * Données envoyées par le citoyen pour prendre un ticket.
 * Le numéro, le jeton, le statut et les dates sont décidés par le serveur.
 */
public record CreateTicketRequest(

        @NotNull(message = "Le service est obligatoire")
        Long serviceTypeId,

        Priority priority,

        @Pattern(regexp = "^0[5-7]\\d{8}$",
                message = "Numéro de téléphone invalide (ex. 0612345678)")
        String phone
) {
    /** Priorité demandée, ou NORMAL si le citoyen n'en a pas indiqué. */
    public Priority priorityOuNormal() {
        return priority != null ? priority : Priority.NORMAL;
    }
}