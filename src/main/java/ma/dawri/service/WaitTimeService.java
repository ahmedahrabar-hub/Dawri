package ma.dawri.service;

import ma.dawri.dto.WaitEstimate;
import ma.dawri.entity.ServiceType;

import java.util.List;

/**
 * Estimation du temps d'attente.
 *
 * attente = (personnes devant ÷ guichets ouverts) × durée moyenne + durée moyenne ÷ 2
 *
 * Le second terme compte la personne déjà en cours de service au guichet.
 * La durée moyenne apprend de la vitesse réelle des agents (ServiceType.updateAverage, EWMA α = 0,2).
 */
public interface WaitTimeService {

    /** Estimation pour un ticket à cette position dans la file du service. */
    WaitEstimate estimer(ServiceType service, int position);

    /** Estimations pour toutes les positions 0..taille-1 de la file (une seule requête). */
    List<WaitEstimate> estimerFile(ServiceType service, int taille);

    /** Nombre de guichets ouverts qui traitent ce service. */
    long guichetsOuverts(Long serviceTypeId);
}
