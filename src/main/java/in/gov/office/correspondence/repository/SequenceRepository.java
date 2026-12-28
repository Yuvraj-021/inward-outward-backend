package in.gov.office.correspondence.repository;

import in.gov.office.correspondence.entity.RegisterSequence;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SequenceRepository extends JpaRepository<RegisterSequence, Long> {
    @Modifying
    @Query(value = "INSERT IGNORE INTO register_sequence(register_type,register_year,next_value) VALUES (:type,:year,1)", nativeQuery = true)
    void ensureSequence(@Param("type") String type, @Param("year") int year);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from RegisterSequence s where s.registerType=:type and s.registerYear=:year")
    Optional<RegisterSequence> lockSequence(@Param("type") String type, @Param("year") int year);

    @Query("select s.nextValue from RegisterSequence s where s.registerType=:type and s.registerYear=:year")
    Optional<Long> findNextValue(@Param("type") String type, @Param("year") int year);
}