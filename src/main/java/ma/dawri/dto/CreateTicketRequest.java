package ma.dawri.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.dawri.entity.Priority;

/**
 * Données envoyées par le citoyen pour prendre un ticket.
 * Le numéro, le jeton, le statut et les dates sont décidés par le serveur.
 *
 * @param qr signature lue dans le QR code affiché à l'entrée de l'agence (facultative) :
 *           si elle est valide, le ticket est marqué « pris sur place » (source QR_CODE)
 */
public record CreateTicketRequest(

        @NotNull(message = "Le service est obligatoire")
        Long serviceTypeId,

        Priority priority,

        @Pattern(regexp = "^0[5-7]\\d{8}$",
                message = "Numéro de téléphone invalide (ex. 0612345678)")
        String phone,

        @Size(max = 64, message = "QR code invalide")
        String qr
) {
    /** Prise de ticket à distance, sans QR code. */
    public CreateTicketRequest(Long serviceTypeId, Priority priority, String phone) {
        this(serviceTypeId, priority, phone, null);
    }

    /** Priorité demandée, ou NORMAL si le citoyen n'en a pas indiqué. */
    public Priority priorityOuNormal() {
        return priority != null ? priority : Priority.NORMAL;
    }
}
