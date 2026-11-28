package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface UserRepository extends JpaRepository<User, Long> {

    List<User> findByOrganizationIdOrderByIdAsc(Long organizationId);

    @Query("SELECT a FROM Agent a WHERE a.counter.id = :counterId")
    Optional<ma.dawri.entity.Agent> findAgentByCounterId(@Param("counterId") Long counterId);

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByIdAndOrganizationId(Long id, Long organizationId);
}
