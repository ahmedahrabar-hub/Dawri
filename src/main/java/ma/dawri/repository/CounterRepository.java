package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.Counter;
import ma.dawri.entity.CounterStatus;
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

    /** Nombre de guichets d'une agence dans cet état (ex. guichets ouverts). */
    long countByBranchIdAndStatus(Long branchId, CounterStatus status);

    /** Nombre de guichets dans cet état qui traitent ce service (ex. guichets OUVERTS pour l'estimation). */
    @Query("SELECT COUNT(c) FROM Counter c JOIN c.services s WHERE s.id = :serviceTypeId AND c.status = :status")
    long countByServiceAndStatus(@Param("serviceTypeId") Long serviceTypeId,
                                 @Param("status") CounterStatus status);
}