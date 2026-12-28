INSERT INTO letter_karyasan_access(letter_id,karyasan,access_level,granted_at)
SELECT l.id,l.karyasan,'ACTIVE',COALESCE(l.created_at,CURRENT_TIMESTAMP(6))
FROM letters l
WHERE l.register_type='INWARD'
  AND NOT EXISTS (
    SELECT 1
    FROM letter_karyasan_access a
    WHERE a.letter_id=l.id
      AND a.karyasan=l.karyasan
      AND a.access_level='ACTIVE'
  );
