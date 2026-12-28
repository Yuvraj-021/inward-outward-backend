package in.gov.office.correspondence.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "letter_karyasan_access")
public class LetterKaryasanAccess {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="letter_id", nullable=false) private Long letterId;
    @Column(nullable=false, length=80) private String karyasan;
    @Column(nullable=false, length=20) private String accessLevel;
    @Column(name="granted_at", nullable=false) private LocalDateTime grantedAt;
    @Column(name="revoked_at") private LocalDateTime revokedAt;
    protected LetterKaryasanAccess() {}
    public LetterKaryasanAccess(Long letterId, String karyasan, String accessLevel) { this.letterId=letterId; this.karyasan=karyasan; this.accessLevel=accessLevel; this.grantedAt=LocalDateTime.now(); }
    public void makeReadOnly(){ this.accessLevel="READ_ONLY"; this.revokedAt=LocalDateTime.now(); }
    public Long getId(){return id;} public Long getLetterId(){return letterId;} public String getKaryasan(){return karyasan;} public String getAccessLevel(){return accessLevel;} public LocalDateTime getGrantedAt(){return grantedAt;} public LocalDateTime getRevokedAt(){return revokedAt;}
}
