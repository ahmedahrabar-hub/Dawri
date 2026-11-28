package ma.dawri.repository;

import ma.dawri.entity.HourlyStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface HourlyStatRepository extends JpaRepository<HourlyStat, Long> {
    @Query("""
            SELECT h FROM HourlyStat h WHERE h.serviceType.branch.id = :branchId
              AND h.date >= :debut AND h.date < :fin
            """)
    List<HourlyStat> trouverPeriode(Long branchId, LocalDate debut, LocalDate fin);
}
