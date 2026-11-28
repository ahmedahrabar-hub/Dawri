package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.Appointment;
import ma.dawri.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    Optional<Appointment> findByAccessToken(String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Appointment a WHERE a.accessToken = :token")
    Optional<Appointment> findByTokenForUpdate(@Param("token") String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Appointment a WHERE a.id = :id")
    Optional<Appointment> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT a FROM Appointment a WHERE a.serviceType.id = :serviceId AND a.slotKey IS NOT NULL
              AND a.startsAt < :until AND a.endsAt > :from
            """)
    List<Appointment> findReserves(@Param("serviceId") Long serviceId,
                                  @Param("from") Instant from, @Param("until") Instant until);

    @Query("SELECT a.id FROM Appointment a WHERE a.status = :status AND a.startsAt <= :limite")
    List<Long> findIdsEnRetard(@Param("status") AppointmentStatus status, @Param("limite") Instant limite);

    @Modifying
    @Query("UPDATE Appointment a SET a.phone = null WHERE a.phone IS NOT NULL AND a.createdAt <= :limite")
    int purgerTelephones(Instant limite);
}
