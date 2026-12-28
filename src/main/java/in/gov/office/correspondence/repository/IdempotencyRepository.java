package in.gov.office.correspondence.repository;

import in.gov.office.correspondence.entity.IdempotencyRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {
    Optional<IdempotencyRecord> findByKey(String key);
    void deleteByLetterId(Long letterId);
}