package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "`क्षेत्रे`")
public class Region {
    @Id
    @Column(name = "`आयडी`", length = 60, nullable = false)
    private String id;

    @Column(name = "`कार्यालयाचे_नाव`", length = 200, nullable = false)
    private String officeName;

    @Column(name = "`क्षेत्राचे_नाव`", length = 100, nullable = false)
    private String regionName;

    @Column(name = "`सक्रिय_वर्ष`", nullable = false)
    private int activeYear;

    @Column(name = "`तयार_केले`", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "`अद्ययावत_केले`", nullable = false)
    private LocalDateTime updatedAt;

    protected Region() {}

    public Region(String id, String officeName, String regionName, int activeYear) {
        this.id = id;
        this.officeName = officeName;
        this.regionName = regionName;
        this.activeYear = activeYear;
    }

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public String getId() { return id; }
    public String getOfficeName() { return officeName; }
    public void setOfficeName(String officeName) { this.officeName = officeName; }
    public String getRegionName() { return regionName; }
    public void setRegionName(String regionName) { this.regionName = regionName; }
    public int getActiveYear() { return activeYear; }
    public void setActiveYear(int activeYear) { this.activeYear = activeYear; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
