package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "`पत्र_इतिहास`")
public class LetterEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`पत्र_आयडी`", nullable = false)
    private Long letterId;

    @Column(name = "`घटनेचा_प्रकार`", length = 40, nullable = false)
    private String eventType;

    @Column(name = "`मागील_कार्यासन`", length = 80)
    private String fromKaryasan;

    @Column(name = "`पुढील_कार्यासन`", length = 80)
    private String toKaryasan;

    @Column(name = "`निर्णय`", length = 40)
    private String decision;

    @Column(name = "`शेरा`", length = 2000)
    private String remarks;

    @Column(name = "`कर्ता`", length = 100, nullable = false)
    private String actor;

    @Column(name = "`तयार_केले`", nullable = false)
    private LocalDateTime createdAt;

    protected LetterEvent() {}

    public LetterEvent(Long id, String type, String from, String to, String decision, String remarks, String actor) {
        letterId = id;
        eventType = type;
        fromKaryasan = from;
        toKaryasan = to;
        this.decision = decision;
        this.remarks = remarks;
        this.actor = actor;
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getLetterId() { return letterId; }
    public String getEventType() { return eventType; }
    public String getFromKaryasan() { return fromKaryasan; }
    public String getToKaryasan() { return toKaryasan; }
    public String getDecision() { return decision; }
    public String getRemarks() { return remarks; }
    public String getActor() { return actor; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
