package ma.dawri.repository;

import ma.dawri.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BranchRepository extends JpaRepository<Branch, Long> {

    /** Agences actives (affichées au citoyen pour prendre un ticket). */
    List<Branch> findByActiveTrue();
}