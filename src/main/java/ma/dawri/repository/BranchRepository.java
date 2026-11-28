package ma.dawri.repository;

import ma.dawri.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface BranchRepository extends JpaRepository<Branch, Long> {

    List<Branch> findByOrganizationIdOrderByIdAsc(Long organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Branch> findByIdAndOrganizationId(Long id, Long organizationId);

    /** Agences actives (affichées au citoyen pour prendre un ticket). */
    List<Branch> findByActiveTrue();
}
