package ma.dawri.service;

import ma.dawri.dto.LiveStatsResponse;

/**
 * Statistiques en direct de la journée, pour le tableau de bord du responsable (partie d'Adnan).
 * Les statistiques historiques (DailyStat, HourlyStat) sont calculées la nuit par Adnan.
 */
public interface LiveStatsService {

    LiveStatsResponse calculer(Long branchId);
}
