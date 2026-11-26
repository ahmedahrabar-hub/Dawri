package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.Counter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CounterRepository extends JpaRepository<Counter, Long> {

    /** Guichets d'une agence, triés par numéro. */
    List<Counter> findByBranchIdOrderByNumberAsc(Long branchId);

    /**
     * Charge le guichet en verrouillant sa ligne jusqu'au commit :
     * deux appels simultanés du MÊME guichet (double-clic) passent l'un après l'autre.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Counter c WHERE c.id = :id")
    Optional<Counter> findByIdForUpdate(@Param("id") Long id);
}