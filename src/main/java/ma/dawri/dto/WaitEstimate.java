package ma.dawri.dto;

/**
 * Attente estimée d'un ticket.
 *
 * @param seconds valeur brute en secondes (null si aucun guichet n'est ouvert pour ce service)
 * @param label   texte affiché au citoyen : une fourchette arrondie, jamais une heure précise
 *                (ex. « environ 15 à 20 min »), car une estimation reste une estimation
 */
public record WaitEstimate(Integer seconds, String label) {

    public static final WaitEstimate SERVICE_FERME = new WaitEstimate(null, "Service momentanément fermé");
}
