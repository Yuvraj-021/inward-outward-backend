-- ============================================================================
-- Standalone Deployment Schema (100% Marathi Tables & Column Names)
-- Hierarchy: क्षेत्रे -> वर्षे -> नोंदवही_क्रम, पत्रे -> इतिहास / प्रवेश / पुनरावृत्ती
-- Zero dependency on any legacy English tables. Safe for fresh deployment.
-- Engine: InnoDB | Charset: utf8mb4 | Collation: utf8mb4_0900_ai_ci
-- ============================================================================

CREATE DATABASE IF NOT EXISTS `inward_outward_db`
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE `inward_outward_db`;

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

-- २. वर्षे (Years under each Region)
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

-- ५. पत्रे (Core Inward / Outward Letters under Region -> Year)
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

-- ६. पत्र_इतिहास (Audit Trail, Karyasan Actions & Reminders)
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
-- Seed Default Region (नाशिक), Active Year (२०२६), and Default Users
-- ============================================================================
INSERT IGNORE INTO `क्षेत्रे` (`आयडी`, `कार्यालयाचे_नाव`, `क्षेत्राचे_नाव`, `सक्रिय_वर्ष`)
VALUES ('nashik', 'आदिवासी विकास आयुक्तालय, महाराष्ट्र राज्य', 'नाशिक', 2027);

INSERT IGNORE INTO `वर्षे` (`क्षेत्र_आयडी`, `वर्ष`, `सक्रिय_आहे`)
VALUES ('nashik', 2027, 1);

INSERT IGNORE INTO `वापरकर्ते` (`वापरकर्ता_आयडी`, `पासवर्ड`, `भूमिका`, `प्रदर्शित_नाव`, `कार्यासन`, `क्षेत्र_आयडी`) VALUES
('superadmin', 'superadmin', 'SUPER_ADMIN', 'सुपर अॅडमिन', NULL, 'nashik'),
('nashik-101-inward', 'nashik-101-inward', 'INWARD', 'आवक विभाग', NULL, 'nashik'),
('nashik-101-outward', 'nashik-101-outward', 'OUTWARD', 'जावक विभाग', NULL, 'nashik'),
('nashik-101-karyasan1', 'nashik-101-karyasan1', 'KARYASAN', 'कार्यासन क्र. १', 'कार्यासन क्र. १', 'nashik'),
('nashik-101-karyasan2', 'nashik-101-karyasan2', 'KARYASAN', 'कार्यासन क्र. २', 'कार्यासन क्र. २', 'nashik'),
('nashik-101-karyasan3', 'nashik-101-karyasan3', 'KARYASAN', 'कार्यासन क्र. ३', 'कार्यासन क्र. ३', 'nashik'),
('nashik-101-karyasan4', 'nashik-101-karyasan4', 'KARYASAN', 'कार्यासन क्र. ४', 'कार्यासन क्र. ४', 'nashik'),
('nashik-101-karyasan5', 'nashik-101-karyasan5', 'KARYASAN', 'कार्यासन क्र. ५', 'कार्यासन क्र. ५', 'nashik'),
('nashik-101-karyasan6', 'nashik-101-karyasan6', 'KARYASAN', 'कार्यासन क्र. ६', 'कार्यासन क्र. ६', 'nashik'),
('nashik-101-karyasan7', 'nashik-101-karyasan7', 'KARYASAN', 'कार्यासन क्र. ७', 'कार्यासन क्र. ७', 'nashik'),
('nashik-101-karyasan8', 'nashik-101-karyasan8', 'KARYASAN', 'कार्यासन क्र. ८', 'कार्यासन क्र. ८', 'nashik'),
('nashik-101-karyasan9', 'nashik-101-karyasan9', 'KARYASAN', 'कार्यासन क्र. ९', 'कार्यासन क्र. ९', 'nashik'),
('nashik-101-karyasan10', 'nashik-101-karyasan10', 'KARYASAN', 'कार्यासन क्र. १०', 'कार्यासन क्र. १०', 'nashik'),
('nashik-101-karyasan11', 'nashik-101-karyasan11', 'KARYASAN', 'कार्यासन क्र. ११', 'कार्यासन क्र. ११', 'nashik'),
('nashik-101-karyasan12', 'nashik-101-karyasan12', 'KARYASAN', 'कार्यासन क्र. १२', 'कार्यासन क्र. १२', 'nashik'),
('nashik-101-karyasan13', 'nashik-101-karyasan13', 'KARYASAN', 'कार्यासन क्र. १३', 'कार्यासन क्र. १३', 'nashik'),
('nashik-101-karyasan14', 'nashik-101-karyasan14', 'KARYASAN', 'कार्यासन क्र. १४', 'कार्यासन क्र. १४', 'nashik'),
('nashik-101-karyasan15', 'nashik-101-karyasan15', 'KARYASAN', 'कार्यासन क्र. १५', 'कार्यासन क्र. १५', 'nashik');

INSERT IGNORE INTO `वापरकर्ते`
    (`वापरकर्ता_आयडी`, `पासवर्ड`, `भूमिका`, `प्रदर्शित_नाव`, `कार्यासन`, `क्षेत्र_आयडी`)
SELECT
    CONCAT('nashik-101-karyasan', `head`.`n`, '(', `sub`.`n`, ')'),
    CONCAT('nashik-101-karyasan', `head`.`n`, '(', `sub`.`n`, ')'),
    'KARYASAN',
    CONCAT('कार्यासन क्र. ', `head`.`marathi`, ' (', `sub`.`marathi`, ')'),
    CONCAT('कार्यासन क्र. ', `head`.`marathi`, ' (', `sub`.`marathi`, ')'),
    'nashik'
FROM (
    SELECT 1 AS `n`, '१' AS `marathi` UNION ALL SELECT 2, '२' UNION ALL
    SELECT 3, '३' UNION ALL SELECT 4, '४' UNION ALL SELECT 5, '५' UNION ALL
    SELECT 6, '६' UNION ALL SELECT 7, '७' UNION ALL SELECT 8, '८' UNION ALL
    SELECT 9, '९' UNION ALL SELECT 10, '१०' UNION ALL SELECT 11, '११' UNION ALL
    SELECT 12, '१२' UNION ALL SELECT 13, '१३' UNION ALL SELECT 14, '१४' UNION ALL
    SELECT 15, '१५'
) AS `head`
CROSS JOIN (
    SELECT 1 AS `n`, '१' AS `marathi` UNION ALL SELECT 2, '२' UNION ALL
    SELECT 3, '३' UNION ALL SELECT 4, '४' UNION ALL SELECT 5, '५' UNION ALL
    SELECT 6, '६' UNION ALL SELECT 7, '७' UNION ALL SELECT 8, '८' UNION ALL
    SELECT 9, '९' UNION ALL SELECT 10, '१०' UNION ALL SELECT 11, '११' UNION ALL
    SELECT 12, '१२' UNION ALL SELECT 13, '१३' UNION ALL SELECT 14, '१४' UNION ALL
    SELECT 15, '१५'
) AS `sub`;
