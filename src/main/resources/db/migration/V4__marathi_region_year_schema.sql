-- ============================================================================
-- V4: Multi-Region -> Year -> Tables Hierarchy (All Marathi Table & Column Names)
-- Engine: InnoDB | Charset: utf8mb4 | Collation: utf8mb4_0900_ai_ci
-- ============================================================================

-- १. क्षेत्रे (Regions / Offices) - Top of Hierarchy
CREATE TABLE IF NOT EXISTS `क्षेत्रे` (
    `आयडी` VARCHAR(60) NOT NULL,
    `कार्यालयाचे_नाव` VARCHAR(200) NOT NULL,
    `क्षेत्राचे_नाव` VARCHAR(100) NOT NULL,
    `सक्रिय_वर्ष` INT NOT NULL,
    `तयार_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `अद्ययावत_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`आयडी`),
    INDEX `idx_क्षेत्र_नाव` (`क्षेत्राचे_नाव`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- २. वर्षे (Financial/Calendar Years under each Region)
CREATE TABLE IF NOT EXISTS `वर्षे` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `क्षेत्र_आयडी` VARCHAR(60) NOT NULL,
    `वर्ष` INT NOT NULL,
    `सक्रिय_आहे` TINYINT(1) NOT NULL DEFAULT 0,
    `तयार_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`आयडी`),
    UNIQUE KEY `uk_क्षेत्र_वर्ष` (`क्षेत्र_आयडी`, `वर्ष`),
    INDEX `idx_वर्षे_सक्रिय` (`क्षेत्र_आयडी`, `सक्रिय_आहे`),
    CONSTRAINT `fk_वर्षे_क्षेत्र` FOREIGN KEY (`क्षेत्र_आयडी`) REFERENCES `क्षेत्रे`(`आयडी`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ३. वापरकर्ते (Users scoped to Region)
CREATE TABLE IF NOT EXISTS `वापरकर्ते` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `वापरकर्ता_आयडी` VARCHAR(80) NOT NULL,
    `पासवर्ड` VARCHAR(255) NOT NULL,
    `भूमिका` VARCHAR(30) NOT NULL,
    `प्रदर्शित_नाव` VARCHAR(150) NOT NULL,
    `कार्यासन` VARCHAR(100) NULL,
    `क्षेत्र_आयडी` VARCHAR(60) NOT NULL,
    `सक्रिय_आहे` TINYINT(1) NOT NULL DEFAULT 1,
    `तयार_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `अद्ययावत_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`आयडी`),
    UNIQUE KEY `uk_वापरकर्ता_आयडी` (`वापरकर्ता_आयडी`),
    INDEX `idx_वापरकर्ता_क्षेत्र_भूमिका` (`क्षेत्र_आयडी`, `भूमिका`),
    CONSTRAINT `fk_वापरकर्ता_क्षेत्र` FOREIGN KEY (`क्षेत्र_आयडी`) REFERENCES `क्षेत्रे`(`आयडी`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ४. नोंदवही_क्रम (Auto-increment sequence per Region -> Year -> Register Type)
CREATE TABLE IF NOT EXISTS `नोंदवही_क्रम` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `क्षेत्र_आयडी` VARCHAR(60) NOT NULL,
    `वर्ष_आयडी` BIGINT NOT NULL,
    `नोंदवही_प्रकार` VARCHAR(20) NOT NULL,
    `नोंदणी_वर्ष` INT NOT NULL,
    `पुढील_क्रमांक` BIGINT NOT NULL DEFAULT 1,
    PRIMARY KEY (`आयडी`),
    UNIQUE KEY `uk_क्रम_क्षेत्र_वर्ष_प्रकार` (`क्षेत्र_आयडी`, `वर्ष_आयडी`, `नोंदवही_प्रकार`, `नोंदणी_वर्ष`),
    CONSTRAINT `fk_क्रम_क्षेत्र` FOREIGN KEY (`क्षेत्र_आयडी`) REFERENCES `क्षेत्रे`(`आयडी`)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT `fk_क्रम_वर्ष` FOREIGN KEY (`वर्ष_आयडी`) REFERENCES `वर्षे`(`आयडी`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ५. पत्रे (Core Inward/Outward Letters under Region -> Year)
CREATE TABLE IF NOT EXISTS `पत्रे` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `क्षेत्र_आयडी` VARCHAR(60) NOT NULL,
    `वर्ष_आयडी` BIGINT NOT NULL,
    `अनुक्रमांक` VARCHAR(40) NOT NULL,
    `नोंदवही_प्रकार` VARCHAR(20) NOT NULL,
    `पत्र_क्रमांक` VARCHAR(80) NOT NULL,
    `पत्र_दिनांक` DATE NOT NULL,
    `नोंदणी_दिनांक` DATE NOT NULL,
    `प्रेषक_किंवा_प्राप्तकर्ता` VARCHAR(200) NOT NULL,
    `पत्र_प्रकार` VARCHAR(40) NOT NULL,
    `कार्यासन` VARCHAR(80) NOT NULL,
    `विषय` VARCHAR(500) NOT NULL,
    `तपशील` TEXT NULL,
    `प्राधान्य` VARCHAR(30) NOT NULL,
    `स्थिती` VARCHAR(30) NOT NULL,
    `तयार_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `अद्ययावत_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    `आवृत्ती` BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (`आयडी`),
    UNIQUE KEY `uk_पत्र_क्षेत्र_वर्ष_अनुक्रमांक` (`क्षेत्र_आयडी`, `वर्ष_आयडी`, `नोंदवही_प्रकार`, `अनुक्रमांक`),
    INDEX `idx_पत्र_क्षेत्र_वर्ष_प्रकार` (`क्षेत्र_आयडी`, `वर्ष_आयडी`, `नोंदवही_प्रकार`),
    INDEX `idx_पत्र_स्थिती_कार्यासन` (`स्थिती`, `कार्यासन`),
    INDEX `idx_पत्र_दिनांक` (`नोंदणी_दिनांक`, `पत्र_दिनांक`),
    CONSTRAINT `fk_पत्र_क्षेत्र` FOREIGN KEY (`क्षेत्र_आयडी`) REFERENCES `क्षेत्रे`(`आयडी`)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT `fk_पत्र_वर्ष` FOREIGN KEY (`वर्ष_आयडी`) REFERENCES `वर्षे`(`आयडी`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ६. पत्र_इतिहास (Audit Trail & Karyasan Actions/Reminders)
CREATE TABLE IF NOT EXISTS `पत्र_इतिहास` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `पत्र_आयडी` BIGINT NOT NULL,
    `घटनेचा_प्रकार` VARCHAR(40) NOT NULL,
    `मागील_कार्यासन` VARCHAR(80) NULL,
    `पुढील_कार्यासन` VARCHAR(80) NULL,
    `निर्णय` VARCHAR(40) NULL,
    `शेरा` VARCHAR(2000) NULL,
    `कर्ता` VARCHAR(100) NOT NULL,
    `तयार_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`आयडी`),
    INDEX `idx_इतिहास_पत्र` (`पत्र_आयडी`, `तयार_केले`),
    CONSTRAINT `fk_इतिहास_पत्र` FOREIGN KEY (`पत्र_आयडी`) REFERENCES `पत्रे`(`आयडी`)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ७. कार्यासन_प्रवेश (Active / Read-only Karyasan access history)
CREATE TABLE IF NOT EXISTS `कार्यासन_प्रवेश` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `पत्र_आयडी` BIGINT NOT NULL,
    `कार्यासन` VARCHAR(80) NOT NULL,
    `प्रवेश_स्तर` VARCHAR(20) NOT NULL,
    `प्रदान_दिनांक` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    `रद्द_दिनांक` TIMESTAMP(6) NULL,
    PRIMARY KEY (`आयडी`),
    INDEX `idx_प्रवेश_कार्यासन` (`कार्यासन`, `प्रवेश_स्तर`),
    CONSTRAINT `fk_प्रवेश_पत्र` FOREIGN KEY (`पत्र_आयडी`) REFERENCES `पत्रे`(`आयडी`)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ८. पुनरावृत्ती_नोंदी (Idempotency Keys)
CREATE TABLE IF NOT EXISTS `पुनरावृत्ती_नोंदी` (
    `आयडी` BIGINT NOT NULL AUTO_INCREMENT,
    `पुनरावृत्ती_की` VARCHAR(100) NOT NULL,
    `पत्र_आयडी` BIGINT NOT NULL,
    `तयार_केले` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (`आयडी`),
    UNIQUE KEY `uk_पुनरावृत्ती_की` (`पुनरावृत्ती_की`),
    CONSTRAINT `fk_पुनरावृत्ती_पत्र` FOREIGN KEY (`पत्र_आयडी`) REFERENCES `पत्रे`(`आयडी`)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ============================================================================
-- Seed Default Region (नाशिक) & Active Year (२०२६) + Users
-- ============================================================================
INSERT IGNORE INTO `क्षेत्रे` (`आयडी`, `कार्यालयाचे_नाव`, `क्षेत्राचे_नाव`, `सक्रिय_वर्ष`)
VALUES ('nashik', 'आदिवासी विकास आयुक्तालय, महाराष्ट्र राज्य', 'नाशिक', 2026);

INSERT IGNORE INTO `वर्षे` (`क्षेत्र_आयडी`, `वर्ष`, `सक्रिय_आहे`)
VALUES ('nashik', 2026, 1);

INSERT IGNORE INTO `वापरकर्ते` (`वापरकर्ता_आयडी`, `पासवर्ड`, `भूमिका`, `प्रदर्शित_नाव`, `कार्यासन`, `क्षेत्र_आयडी`) VALUES
('superadmin', 'superadmin', 'SUPER_ADMIN', 'सुपर अॅडमिन', NULL, 'nashik'),
('inward', 'inward', 'INWARD', 'आवक विभाग', NULL, 'nashik'),
('outward', 'outward', 'OUTWARD', 'जावक विभाग', NULL, 'nashik'),
('karyasan1', 'karyasan1', 'KARYASAN', 'कार्यासन क्र. १', 'कार्यासन क्र. १', 'nashik'),
('karyasan2', 'karyasan2', 'KARYASAN', 'कार्यासन क्र. २', 'कार्यासन क्र. २', 'nashik'),
('karyasan3', 'karyasan3', 'KARYASAN', 'कार्यासन क्र. ३', 'कार्यासन क्र. ३', 'nashik'),
('karyasan4', 'karyasan4', 'KARYASAN', 'कार्यासन क्र. ४', 'कार्यासन क्र. ४', 'nashik'),
('karyasan5', 'karyasan5', 'KARYASAN', 'कार्यासन क्र. ५', 'कार्यासन क्र. ५', 'nashik'),
('karyasan6', 'karyasan6', 'KARYASAN', 'कार्यासन क्र. ६', 'कार्यासन क्र. ६', 'nashik'),
('karyasan7', 'karyasan7', 'KARYASAN', 'कार्यासन क्र. ७', 'कार्यासन क्र. ७', 'nashik'),
('karyasan8', 'karyasan8', 'KARYASAN', 'कार्यासन क्र. ८', 'कार्यासन क्र. ८', 'nashik'),
('karyasan9', 'karyasan9', 'KARYASAN', 'कार्यासन क्र. ९', 'कार्यासन क्र. ९', 'nashik'),
('karyasan10', 'karyasan10', 'KARYASAN', 'कार्यासन क्र. १०', 'कार्यासन क्र. १०', 'nashik');

-- ============================================================================
-- Migrate existing data from legacy English tables into Marathi hierarchy
-- ============================================================================
SET @default_year_id = (SELECT `आयडी` FROM `वर्षे` WHERE `क्षेत्र_आयडी` = 'nashik' AND `वर्ष` = 2026 LIMIT 1);

INSERT IGNORE INTO `नोंदवही_क्रम` (`क्षेत्र_आयडी`, `वर्ष_आयडी`, `नोंदवही_प्रकार`, `नोंदणी_वर्ष`, `पुढील_क्रमांक`)
SELECT 'nashik', @default_year_id, rs.register_type, rs.register_year, rs.next_value
FROM register_sequence rs;

INSERT IGNORE INTO `पत्रे` (
    `आयडी`, `क्षेत्र_आयडी`, `वर्ष_आयडी`, `अनुक्रमांक`, `नोंदवही_प्रकार`,
    `पत्र_क्रमांक`, `पत्र_दिनांक`, `नोंदणी_दिनांक`, `प्रेषक_किंवा_प्राप्तकर्ता`,
    `पत्र_प्रकार`, `कार्यासन`, `विषय`, `तपशील`, `प्राधान्य`, `स्थिती`,
    `तयार_केले`, `अद्ययावत_केले`, `आवृत्ती`
)
SELECT
    l.id, 'nashik', @default_year_id, l.serial_number, l.register_type,
    l.letter_number, l.letter_date, l.received_date, l.sender,
    l.letter_type, l.karyasan, l.subject, l.details, l.priority, l.status,
    l.created_at, l.updated_at, l.version
FROM letters l;

INSERT IGNORE INTO `पत्र_इतिहास` (
    `आयडी`, `पत्र_आयडी`, `घटनेचा_प्रकार`, `मागील_कार्यासन`, `पुढील_कार्यासन`,
    `निर्णय`, `शेरा`, `कर्ता`, `तयार_केले`
)
SELECT
    e.id, e.letter_id, e.event_type, e.from_karyasan, e.to_karyasan,
    e.decision, e.remarks, e.actor, e.created_at
FROM letter_events e;

INSERT IGNORE INTO `कार्यासन_प्रवेश` (
    `आयडी`, `पत्र_आयडी`, `कार्यासन`, `प्रवेश_स्तर`, `प्रदान_दिनांक`, `रद्द_दिनांक`
)
SELECT
    a.id, a.letter_id, a.karyasan, a.access_level, a.granted_at, a.revoked_at
FROM letter_karyasan_access a;

INSERT IGNORE INTO `पुनरावृत्ती_नोंदी` (
    `आयडी`, `पुनरावृत्ती_की`, `पत्र_आयडी`, `तयार_केले`
)
SELECT
    i.id, i.idem_key, i.letter_id, i.created_at
FROM idempotency_records i;
