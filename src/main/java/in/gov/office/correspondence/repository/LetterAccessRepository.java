package in.gov.office.correspondence.repository;

import in.gov.office.correspondence.entity.LetterKaryasanAccess;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LetterAccessRepository extends JpaRepository<LetterKaryasanAccess, Long> {
    List<LetterKaryasanAccess> findByLetterIdOrderByGrantedAtAsc(Long letterId);
    Optional<LetterKaryasanAccess> findByLetterIdAndKaryasan(Long letterId, String karyasan);
    void deleteByLetterId(Long letterId);
}
