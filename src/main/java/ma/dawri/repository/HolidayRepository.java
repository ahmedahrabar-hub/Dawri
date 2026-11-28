package ma.dawri.repository;

import ma.dawri.entity.Holiday;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {
    List<Holiday> findByOrganizationIdOrderByDateDesc(Long organizationId);

    Optional<Holiday> findByOrganizationIdAndDate(Long organizationId, LocalDate date);
}
