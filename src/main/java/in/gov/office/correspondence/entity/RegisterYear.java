package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "`वर्षे`",
    uniqueConstraints = @UniqueConstraint(columnNames = {"`क्षेत्र_आयडी`", "`वर्ष`"})
)
public class RegisterYear {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`क्षेत्र_आयडी`", length = 60, nullable = false)
    private String regionId;

    @Column(name = "`वर्ष`", nullable = false)
    private int year;

    @Column(name = "`सक्रिय_आहे`", nullable = false)
    private boolean active;

    @Column(name = "`तयार_केले`", nullable = false)
    private LocalDateTime createdAt;

    protected RegisterYear() {}

    public RegisterYear(String regionId, int year, boolean active) {
        this.regionId = regionId;
        this.year = year;
        this.active = active;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getRegionId() { return regionId; }
    public int getYear() { return year; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
