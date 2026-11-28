package ma.dawri.repository;

import jakarta.persistence.LockModeType;
import ma.dawri.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.Collection;

public interface UserRepository extends JpaRepository<User, Long> {

    List<User> findByOrganizationIdOrderByIdAsc(Long organizationId);

    List<User> findByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);

    @Query("SELECT a FROM Agent a WHERE a.counter.id = :counterId")
    Optional<ma.dawri.entity.Agent> findAgentByCounterId(@Param("counterId") Long counterId);

    @Query("""
            SELECT (COUNT(a) > 0) FROM Agent a JOIN a.counter c JOIN c.services s
            WHERE a.id = :agentId AND a.active = true AND a.organization.id = :organizationId
              AND c.active = true AND c.branch.active = true AND c.branch.organization.id = :organizationId
              AND s.id = :serviceId AND s.active = true AND s.branch.id = c.branch.id
            """)
    boolean agentAutorisePourFile(Long agentId, Long organizationId, Long serviceId);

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
