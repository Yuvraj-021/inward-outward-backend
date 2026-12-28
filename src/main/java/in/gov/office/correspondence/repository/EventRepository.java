package in.gov.office.correspondence.repository;

import in.gov.office.correspondence.entity.LetterEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<LetterEvent, Long> {
    List<LetterEvent> findByLetterIdOrderByCreatedAtAsc(Long letterId);
    void deleteByLetterId(Long letterId);
}
