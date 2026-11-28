package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.PushSubscription;
import ma.dawri.entity.TicketStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PushSubscription> findByTicketIdAndEndpointHash(Long ticketId, String endpointHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM PushSubscription s WHERE s.id = :id")
    Optional<PushSubscription> findByIdForUpdate(Long id);

    List<PushSubscription> findByTicketIdAndActiveTrue(Long ticketId);

    /** Rattrape un événement manqué, même après un redémarrage. Même rang que TicketRepository.countAhead. */
    @Query("""
            SELECT DISTINCT t.id FROM PushSubscription s JOIN s.ticket t
            WHERE s.active = true AND t.status = :waiting
              AND NOT EXISTS (SELECT 1 FROM Notification n WHERE n.subscription = s)
              AND :seuil >= (SELECT COUNT(a) FROM Ticket a WHERE a.serviceType = t.serviceType
                             AND a.status = :waiting AND (a.queueRank < t.queueRank
                             OR (a.queueRank = t.queueRank AND a.id < t.id)))
            ORDER BY t.id
            """)
    List<Long> trouverTicketsSansNotification(TicketStatus waiting, int seuil, Pageable page);
}
