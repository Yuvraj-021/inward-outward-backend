package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "`पुनरावृत्ती_नोंदी`")
public class IdempotencyRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`पुनरावृत्ती_की`", unique = true, nullable = false, length = 100)
    private String key;

    @Column(name = "`पत्र_आयडी`", nullable = false)
    private Long letterId;

    @Column(name = "`तयार_केले`", nullable = false)
    private LocalDateTime createdAt;

    protected IdempotencyRecord() {}

    public IdempotencyRecord(String k, Long l) {
        key = k;
        letterId = l;
        createdAt = LocalDateTime.now();
    }

    public Long getLetterId() { return letterId; }
}
