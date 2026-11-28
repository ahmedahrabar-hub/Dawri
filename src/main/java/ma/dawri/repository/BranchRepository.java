package ma.dawri.repository;

import ma.dawri.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;

public interface BranchRepository extends JpaRepository<Branch, Long> {

    List<Branch> findByOrganizationIdOrderByIdAsc(Long organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Branch> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByIdAndActiveTrue(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Branch b WHERE b.id = :id")
    Optional<Branch> findByIdForUpdate(Long id);

    @Query("""
            SELECT CASE WHEN EXISTS (SELECT h.id FROM Holiday h WHERE h.organization = b.organization
                                      AND h.date = :date AND h.active = true)
                          OR EXISTS (SELECT c.id FROM ExceptionalClosure c WHERE c.branch = b
                                     AND c.date = :date AND c.active = true)
                        THEN true ELSE false END
            FROM Branch b WHERE b.id = :branchId
            """)
    boolean estFermeeLe(Long branchId, LocalDate date);

    /** Agences actives (affichées au citoyen pour prendre un ticket). */
    List<Branch> findByActiveTrue();
}
