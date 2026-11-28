package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.ServiceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ServiceTypeRepository extends JpaRepository<ServiceType, Long> {

    List<ServiceType> findByBranchIdOrderByIdAsc(Long branchId);

    /** Services actifs d'une agence. */
    List<ServiceType> findByBranchIdAndActiveTrue(Long branchId);

    boolean existsByIdAndBranchId(Long id, Long branchId);

    boolean existsByIdAndBranchIdAndActiveTrue(Long id, Long branchId);

    /**
     * Charge le service en verrouillant sa ligne (SELECT ... FOR UPDATE)
     * jusqu'à la fin de la transaction : les prises de ticket d'un même
     * service sont ainsi numérotées l'une après l'autre, sans doublon.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ServiceType s WHERE s.id = :id")
    Optional<ServiceType> findByIdForUpdate(@Param("id") Long id);
}
