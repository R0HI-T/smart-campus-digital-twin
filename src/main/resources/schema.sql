ALTER TABLE building_entity
    MODIFY COLUMN campus_id BIGINT NOT NULL;

ALTER TABLE floor_entity
    MODIFY COLUMN building_id BIGINT NOT NULL;

ALTER TABLE room_entity
    MODIFY COLUMN floor_id BIGINT NOT NULL;

ALTER TABLE computer_entity
    MODIFY COLUMN lab_id BIGINT NOT NULL;
