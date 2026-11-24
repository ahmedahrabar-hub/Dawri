package ma.dawri.service;

import ma.dawri.dto.BranchResponse;
import ma.dawri.dto.DisplayMessage;
import ma.dawri.dto.QrResponse;

import java.util.List;

/**
 * Informations publiques d'une agence, pour la page d'accueil du citoyen.
 */
public interface BranchService {

    /** L'agence, ses horaires et chacun de ses services actifs avec l'attente du moment. */
    BranchResponse getPublicView(Long branchId);

    /** Les derniers appels de l'agence, du plus récent au plus ancien (écran de la salle). */
    List<DisplayMessage> recentCalls(Long branchId);

    /** Le QR code signé de l'agence, à imprimer et afficher à l'entrée. */
    QrResponse qrCode(Long branchId);
}
