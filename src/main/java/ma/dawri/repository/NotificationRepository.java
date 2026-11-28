package ma.dawri.repository;

import ma.dawri.entity.Notification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Optional<Notification> findBySubscriptionId(Long subscriptionId);

    @Query("""
            SELECT n.id FROM Notification n WHERE n.nextAttemptAt <= :maintenant
            ORDER BY n.nextAttemptAt, n.id
            """)
    List<Long> trouverEnvoisDus(Instant maintenant, Pageable page);

    @Query("SELECT n.subscription.id FROM Notification n WHERE n.id = :id")
    Optional<Long> trouverAbonnement(Long id);
}
