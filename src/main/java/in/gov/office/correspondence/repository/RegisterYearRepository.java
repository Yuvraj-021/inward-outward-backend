package in.gov.office.correspondence.repository;

import in.gov.office.correspondence.entity.RegisterYear;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegisterYearRepository extends JpaRepository<RegisterYear, Long> {
    List<RegisterYear> findByRegionIdOrderByYearAsc(String regionId);
    Optional<RegisterYear> findByRegionIdAndYear(String regionId, int year);
    Optional<RegisterYear> findByRegionIdAndActiveTrue(String regionId);
}
