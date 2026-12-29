package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "`पत्रे`")
public class Letter {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`क्षेत्र_आयडी`", length = 60, nullable = false)
    private String regionId;

    @Column(name = "`वर्ष_आयडी`", nullable = false)
    private Long yearId;

    @Column(name = "`अनुक्रमांक`", length = 40, nullable = false)
    private String serialNumber;

    @Column(name = "`नोंदवही_प्रकार`", length = 20, nullable = false)
    private String registerType;

    @Column(name = "`पत्र_क्रमांक`", length = 80, nullable = false)
    private String letterNumber;

    @Column(name = "`पत्र_दिनांक`", nullable = false)
    private LocalDate letterDate;

    @Column(name = "`नोंदणी_दिनांक`", nullable = false)
    private LocalDate receivedDate;

    @Column(name = "`प्रेषक_किंवा_प्राप्तकर्ता`", length = 200, nullable = false)
    private String sender;

    @Column(name = "`पत्र_प्रकार`", length = 40, nullable = false)
    private String letterType;

    @Column(name = "`कार्यासन`", length = 80, nullable = false)
    private String karyasan;

    @Column(name = "`विषय`", length = 500, nullable = false)
    private String subject;

    @Column(name = "`तपशील`", columnDefinition = "TEXT")
    private String details;

    @Column(name = "`प्राधान्य`", length = 30, nullable = false)
    private String priority;

    @Column(name = "`स्थिती`", length = 30, nullable = false)
    private String status;

    @Column(name = "`तयार_केले`", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "`अद्ययावत_केले`", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "`आवृत्ती`", nullable = false)
    private long version;

    @PrePersist
    void create() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void update() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getRegionId() { return regionId; }
    public void setRegionId(String regionId) { this.regionId = regionId; }
    public Long getYearId() { return yearId; }
    public void setYearId(Long yearId) { this.yearId = yearId; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String v) { serialNumber = v; }
    public String getRegisterType() { return registerType; }
    public void setRegisterType(String v) { registerType = v; }
    public String getLetterNumber() { return letterNumber; }
    public void setLetterNumber(String v) { letterNumber = v; }
    public LocalDate getLetterDate() { return letterDate; }
    public void setLetterDate(LocalDate v) { letterDate = v; }
    public LocalDate getReceivedDate() { return receivedDate; }
    public void setReceivedDate(LocalDate v) { receivedDate = v; }
    public String getSender() { return sender; }
    public void setSender(String v) { sender = v; }
    public String getLetterType() { return letterType; }
    public void setLetterType(String v) { letterType = v; }
    public String getKaryasan() { return karyasan; }
    public void setKaryasan(String v) { karyasan = v; }
    public String getSubject() { return subject; }
    public void setSubject(String v) { subject = v; }
    public String getDetails() { return details; }
    public void setDetails(String v) { details = v; }
    public String getPriority() { return priority; }
    public void setPriority(String v) { priority = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
}
