package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "`कार्यासन_प्रवेश`")
public class LetterKaryasanAccess {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`पत्र_आयडी`", nullable = false)
    private Long letterId;

    @Column(name = "`कार्यासन`", nullable = false, length = 80)
    private String karyasan;

    @Column(name = "`प्रवेश_स्तर`", nullable = false, length = 20)
    private String accessLevel;

    @Column(name = "`प्रदान_दिनांक`", nullable = false)
    private LocalDateTime grantedAt;

    @Column(name = "`रद्द_दिनांक`")
    private LocalDateTime revokedAt;

    protected LetterKaryasanAccess() {}

    public LetterKaryasanAccess(Long letterId, String karyasan, String accessLevel) {
        this.letterId = letterId;
        this.karyasan = karyasan;
        this.accessLevel = accessLevel;
        this.grantedAt = LocalDateTime.now();
    }

    public void makeReadOnly() {
        this.accessLevel = "READ_ONLY";
        this.revokedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getLetterId() { return letterId; }
    public String getKaryasan() { return karyasan; }
    public String getAccessLevel() { return accessLevel; }
    public LocalDateTime getGrantedAt() { return grantedAt; }
    public LocalDateTime getRevokedAt() { return revokedAt; }
}
