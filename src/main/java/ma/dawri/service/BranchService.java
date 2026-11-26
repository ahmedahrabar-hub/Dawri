package ma.dawri.service;

import ma.dawri.dto.BranchResponse;

/**
 * Informations publiques d'une agence, pour la page d'accueil du citoyen.
 */
public interface BranchService {

    /** L'agence, ses horaires et chacun de ses services actifs avec l'attente du moment. */
    BranchResponse getPublicView(Long branchId);
}
