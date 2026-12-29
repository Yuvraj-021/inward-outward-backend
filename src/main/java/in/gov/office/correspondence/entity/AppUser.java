package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "`वापरकर्ते`")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`वापरकर्ता_आयडी`", length = 80, nullable = false, unique = true)
    private String username;

    @Column(name = "`पासवर्ड`", length = 255, nullable = false)
    private String password;

    @Column(name = "`भूमिका`", length = 30, nullable = false)
    private String role;

    @Column(name = "`प्रदर्शित_नाव`", length = 150, nullable = false)
    private String displayName;

    @Column(name = "`कार्यासन`", length = 100)
    private String karyasan;

    @Column(name = "`क्षेत्र_आयडी`", length = 60, nullable = false)
    private String regionId;

    @Column(name = "`सक्रिय_आहे`", nullable = false)
    private boolean active = true;

    @Column(name = "`तयार_केले`", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "`अद्ययावत_केले`", nullable = false)
    private LocalDateTime updatedAt;

    protected AppUser() {}

    public AppUser(String username, String password, String role, String displayName, String karyasan, String regionId) {
        this.username = username;
        this.password = password;
        this.role = role;
        this.displayName = displayName;
        this.karyasan = karyasan;
        this.regionId = regionId;
        this.active = true;
    }

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getKaryasan() { return karyasan; }
    public void setKaryasan(String karyasan) { this.karyasan = karyasan; }
    public String getRegionId() { return regionId; }
    public void setRegionId(String regionId) { this.regionId = regionId; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
