package ma.dawri.repository;

import ma.dawri.entity.ExceptionalClosure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExceptionalClosureRepository extends JpaRepository<ExceptionalClosure, Long> {
    List<ExceptionalClosure> findByBranchIdOrderByDateDesc(Long branchId);

    Optional<ExceptionalClosure> findByBranchIdAndDate(Long branchId, LocalDate date);
}
