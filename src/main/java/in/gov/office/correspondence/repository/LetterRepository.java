package in.gov.office.correspondence.repository;

import in.gov.office.correspondence.entity.Letter;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LetterRepository extends JpaRepository<Letter, Long> {
    List<Letter> findByRegisterTypeOrderByCreatedAtDesc(String type);

    @Query("""
        select l from Letter l
        where l.registerType = :type
          and (
            lower(l.serialNumber) like lower(concat('%', :q, '%'))
            or lower(l.letterNumber) like lower(concat('%', :q, '%'))
            or lower(l.sender) like lower(concat('%', :q, '%'))
            or lower(l.letterType) like lower(concat('%', :q, '%'))
            or lower(l.karyasan) like lower(concat('%', :q, '%'))
            or lower(l.subject) like lower(concat('%', :q, '%'))
            or lower(coalesce(l.details, '')) like lower(concat('%', :q, '%'))
          )
        order by l.createdAt desc
        """)
    List<Letter> searchByRegisterType(@Param("type") String type, @Param("q") String query);

    long countByRegisterType(String type);
    long countByStatus(String status);
    long countByKaryasanAndStatus(String karyasan, String status);
}