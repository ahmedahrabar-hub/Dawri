package ma.dawri.repository;

import ma.dawri.entity.Counter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CounterRepository extends JpaRepository<Counter, Long> {

    /** Guichets d'une agence, triés par numéro. */
    List<Counter> findByBranchIdOrderByNumberAsc(Long branchId);
}