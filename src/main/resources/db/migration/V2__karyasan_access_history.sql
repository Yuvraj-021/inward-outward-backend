CREATE TABLE letter_karyasan_access (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 letter_id BIGINT NOT NULL,
 karyasan VARCHAR(80) NOT NULL,
 access_level VARCHAR(20) NOT NULL,
 granted_at TIMESTAMP(6) NOT NULL,
 revoked_at TIMESTAMP(6) NULL,
 CONSTRAINT fk_access_letter FOREIGN KEY(letter_id) REFERENCES letters(id),
 INDEX idx_access_karyasan(karyasan,access_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO letter_karyasan_access(letter_id,karyasan,access_level,granted_at)
 SELECT id,karyasan,'ACTIVE',COALESCE(created_at,CURRENT_TIMESTAMP(6)) FROM letters WHERE register_type='INWARD';
