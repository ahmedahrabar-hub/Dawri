package ma.dawri.repository;

import ma.dawri.entity.DailyStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface DailyStatRepository extends JpaRepository<DailyStat, Long> {
    @Query("""
            SELECT d FROM DailyStat d WHERE d.serviceType.branch.id = :branchId
              AND d.date >= :debut AND d.date < :fin
            """)
    List<DailyStat> trouverPeriode(Long branchId, LocalDate debut, LocalDate fin);
}
