ALTER TABLE building_entity
    MODIFY COLUMN campus_id BIGINT NOT NULL;

ALTER TABLE floor_entity
    MODIFY COLUMN building_id BIGINT NOT NULL;

ALTER TABLE room_entity
    MODIFY COLUMN floor_id BIGINT NOT NULL;

ALTER TABLE computer_entity
    MODIFY COLUMN lab_id BIGINT NULL;

UPDATE room_entity
SET room_category = CASE room_type
    WHEN 'CLASSROOM' THEN 'CLASSROOM'
    WHEN 'LAB' THEN 'LAB'
    ELSE 'OTHER'
END
WHERE room_category IS NULL;

ALTER TABLE room_entity
    MODIFY COLUMN room_category VARCHAR(32) NOT NULL DEFAULT 'OTHER';
