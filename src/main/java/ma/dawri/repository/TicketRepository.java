package ma.dawri.repository;

import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Accès aux tickets. La requête « appeler le suivant » (SKIP LOCKED)
 * sera ajoutée à l'étape 4.
 */
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    /** Retrouve un ticket grâce au lien secret du citoyen. */
    Optional<Ticket> findByAccessToken(String accessToken);

    /** Nombre de tickets déjà pris aujourd'hui pour ce service (pour numéroter A001, A002...). */
    long countByServiceTypeIdAndTicketDate(Long serviceTypeId, LocalDate ticketDate);

    /**
     * Nombre de tickets en attente qui passeront AVANT ce ticket,
     * dans le même ordre que « appeler le suivant » :
     * priorité la plus forte d'abord, puis le plus ancien.
     */
    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.serviceType.id = :serviceTypeId
              AND t.status = :waiting
              AND (t.priorityWeight > :poids
                   OR (t.priorityWeight = :poids AND t.createdAt < :createdAt))
            """)
    long countAhead(@Param("serviceTypeId") Long serviceTypeId,
                    @Param("poids") int poids,
                    @Param("createdAt") Instant createdAt,
                    @Param("waiting") TicketStatus waiting);
}