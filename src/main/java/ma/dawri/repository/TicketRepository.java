package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Accès aux tickets, dont la requête « appeler le suivant » (SKIP LOCKED).
 */
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    /**
     * Charge un ticket en verrouillant sa ligne jusqu'au commit :
     * deux actions simultanées sur le même ticket (ex. deux clics sur « Servi ») passent l'une après l'autre.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.id = :id")
    Optional<Ticket> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.id = :id AND t.counter.id = :counterId")
    Optional<Ticket> findByIdAndCounterIdForUpdate(Long id, Long counterId);

    /** Retrouve un ticket grâce au lien secret du citoyen. */
    Optional<Ticket> findByAccessToken(String accessToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.accessToken = :token")
    Optional<Ticket> findByAccessTokenForUpdate(String token);

    /**
     * Numéros déjà distribués aujourd'hui avec ce préfixe dans l'agence, y compris les tickets
     * transférés depuis vers un autre service : un ticket transféré garde son numéro (B001),
     * donc ce numéro ne doit jamais être redonné dans la journée.
     */
    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.serviceType.branch.id = :branchId
              AND t.ticketDate = :jour
              AND t.number LIKE CONCAT(:prefixe, '%')
            """)
    long countNumerosDistribues(@Param("branchId") Long branchId,
                                @Param("prefixe") String prefixe,
                                @Param("jour") LocalDate jour);

    /**
     * Nombre de tickets en attente qui passeront AVANT ce ticket, dans le même ordre que
     * « appeler le suivant » : rang croissant (arrivée avancée de 20 min par point de priorité),
     * puis identifiant croissant en cas d'égalité parfaite.
     */
    @Query("""
            SELECT COUNT(t) FROM Ticket t
            WHERE t.serviceType.id = :serviceTypeId
              AND t.status = :waiting
              AND (t.queueRank < :rang OR (t.queueRank = :rang AND t.id < :id))
            """)
    long countAhead(@Param("serviceTypeId") Long serviceTypeId,
                    @Param("rang") Instant rang,
                    @Param("id") Long id,
                    @Param("waiting") TicketStatus waiting);

    /**
     * Prochain ticket à appeler parmi les services du guichet.
     * FOR UPDATE verrouille la ligne trouvée jusqu'au commit ;
     * SKIP LOCKED saute les lignes déjà verrouillées par un autre agent :
     * deux agents ne peuvent jamais obtenir le même ticket, et aucun n'attend l'autre.
     * Requête native : JPQL ne connaît pas SKIP LOCKED (spécifique à MySQL 8 / PostgreSQL).
     */
    @Query(value = """
            SELECT * FROM ticket
            WHERE service_type_id IN (:serviceIds)
              AND status = 'WAITING'
            ORDER BY queue_rank ASC, id ASC
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<Ticket> findNextWaitingForUpdate(@Param("serviceIds") Collection<Long> serviceIds);

    /**
     * Tickets d'un service dans un état donné, dans l'ordre d'appel
     * (rang croissant, puis identifiant) : l'indice dans la liste = la position.
     */
    List<Ticket> findByServiceTypeIdAndStatusOrderByQueueRankAscIdAsc(Long serviceTypeId, TicketStatus status);

    /** Tickets appelés avant cette heure et toujours en attente du citoyen (absences automatiques). */
    List<Ticket> findByStatusAndCalledAtBefore(TicketStatus status, Instant limite);

    /** Tickets d'une agence encore dans cet état, pris jusqu'à ce jour inclus (clôture de la journée). */
    List<Ticket> findByServiceTypeBranchIdAndStatusAndTicketDateLessThanEqual(
            Long branchId, TicketStatus status, LocalDate jour);

    /** Rattrapage des tickets créés avant la colonne queue_rank (même formule que Ticket.rangDansLaFile). */
    @Modifying
    @Query(value = """
            UPDATE ticket
            SET queue_rank = DATE_SUB(created_at, INTERVAL priority_weight * 20 MINUTE)
            WHERE queue_rank IS NULL
            """, nativeQuery = true)
    int rattraperRangs();

    /** Le ticket d'un guichet dans un état donné (ex. le ticket CALLED en cours). */
    Optional<Ticket> findFirstByCounterIdAndStatus(Long counterId, TicketStatus status);

    /** Les derniers appels d'une agence, du plus récent au plus ancien (écran de la salle). */
    List<Ticket> findTop6ByServiceTypeBranchIdAndCalledAtIsNotNullOrderByCalledAtDesc(Long branchId);

    /** Compteurs de la journée pour les statistiques en direct. */
    long countByServiceTypeIdAndStatusAndTicketDate(Long serviceTypeId, TicketStatus status, LocalDate jour);

    long countByServiceTypeBranchIdAndStatus(Long branchId, TicketStatus status);

    long countByServiceTypeBranchIdAndStatusAndTicketDate(Long branchId, TicketStatus status, LocalDate jour);

    /** Projection sans téléphone ni lien citoyen pour calculer les statistiques. */
    @Query("""
            SELECT t.serviceType.id AS serviceId, t.createdAt AS createdAt,
                   t.calledAt AS calledAt, t.estimatedWaitSeconds AS estimatedWaitSeconds
            FROM Ticket t WHERE t.serviceType.branch.id = :branchId
              AND t.ticketDate >= :debut AND t.ticketDate < :fin
            """)
    List<StatTicket> trouverPourStatistiques(Long branchId, LocalDate debut, LocalDate fin);

    interface StatTicket {
        Long getServiceId();
        Instant getCreatedAt();
        Instant getCalledAt();
        Integer getEstimatedWaitSeconds();
    }

    /** Attente réelle moyenne (appel − prise) des tickets appelés ce jour-là dans l'agence, en secondes. */
    @Query(value = """
            SELECT AVG(TIMESTAMPDIFF(SECOND, t.created_at, t.called_at))
            FROM ticket t JOIN service_type s ON s.id = t.service_type_id
            WHERE s.branch_id = :branchId AND t.ticket_date = :jour AND t.called_at IS NOT NULL
            """, nativeQuery = true)
    Double attenteMoyenneSecondes(@Param("branchId") Long branchId, @Param("jour") LocalDate jour);

    /** Durée moyenne d'un passage servi (servi − appel) ce jour-là dans l'agence, en secondes. */
    @Query(value = """
            SELECT AVG(TIMESTAMPDIFF(SECOND, t.called_at, t.served_at))
            FROM ticket t JOIN service_type s ON s.id = t.service_type_id
            WHERE s.branch_id = :branchId AND t.ticket_date = :jour AND t.status = 'SERVED'
            """, nativeQuery = true)
    Double dureeServiceMoyenneSecondes(@Param("branchId") Long branchId, @Param("jour") LocalDate jour);

    /** Tickets d'un numéro de téléphone dans ces états (anti-abus : tickets actifs par téléphone). */
    long countByPhoneAndStatusIn(String phone, Collection<TicketStatus> statuts);

    /** Le pointage ne prolonge pas la conservation du numéro collecté à la réservation. */
    @Modifying
    @Query("""
            UPDATE Ticket t SET t.phone = null WHERE t.phone IS NOT NULL
              AND (t.createdAt <= :limite OR EXISTS (SELECT a.id FROM Appointment a
                   WHERE a.ticket = t AND a.createdAt <= :limite))
            """)
    int purgerTelephones(Instant limite);

    /** Nombre de tickets d'un service dans un état donné (ex. combien attendent). */
    long countByServiceTypeIdAndStatus(Long serviceTypeId, TicketStatus status);

    /** Le guichet a-t-il déjà un ticket dans cet état (ex. CALLED, non terminé) ? */
    boolean existsByCounterIdAndStatus(Long counterId, TicketStatus status);
}
