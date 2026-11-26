package ma.dawri.dto;

/**
 * QR code à imprimer et afficher à l'entrée d'une agence.
 *
 * @param path adresse relative de prise de ticket, signature comprise (le QR code encode l'adresse complète)
 */
public record QrResponse(Long branchId, String branchName, String path) {
}
