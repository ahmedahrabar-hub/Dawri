package ma.dawri.repository;

import ma.dawri.entity.ServiceType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceTypeRepository extends JpaRepository<ServiceType, Long> {

    /** Services actifs d'une agence. */
    List<ServiceType> findByBranchIdAndActiveTrue(Long branchId);
}