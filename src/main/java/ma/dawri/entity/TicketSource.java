package ma.dawri.entity;

/**
 * Canal par lequel le ticket a été pris.
 */
public enum TicketSource {

    EN_LIGNE,
    QR_CODE,
    GUICHET;

    /**
     * Indique si le ticket a été pris depuis le téléphone du citoyen.
     * La limite de tickets actifs par téléphone ne s'applique qu'à ces tickets.
     */
    public boolean depuisTelephone() {
        return this != GUICHET;
    }
}
