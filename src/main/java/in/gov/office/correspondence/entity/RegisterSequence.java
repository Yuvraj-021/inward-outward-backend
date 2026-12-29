package in.gov.office.correspondence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "`नोंदवही_क्रम`")
public class RegisterSequence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "`आयडी`")
    private Long id;

    @Column(name = "`क्षेत्र_आयडी`", length = 60, nullable = false)
    private String regionId;

    @Column(name = "`वर्ष_आयडी`", nullable = false)
    private Long yearId;

    @Column(name = "`नोंदवही_प्रकार`", length = 20, nullable = false)
    private String registerType;

    @Column(name = "`नोंदणी_वर्ष`", nullable = false)
    private int registerYear;

    @Column(name = "`पुढील_क्रमांक`", nullable = false)
    private long nextValue;

    protected RegisterSequence() {}

    public RegisterSequence(String regionId, Long yearId, String type, int year, long nextValue) {
        this.regionId = regionId;
        this.yearId = yearId;
        this.registerType = type;
        this.registerYear = year;
        this.nextValue = nextValue;
    }

    public long take() { return nextValue++; }
    public Long getId() { return id; }
    public long getNextValue() { return nextValue; }
}
