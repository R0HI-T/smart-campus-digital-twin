package com.smartcampus.smart_campus.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.smartcampus.smart_campus.CampusDataInitializer;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CampusRepositoryIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private CampusRepository campusRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CampusDataInitializer campusDataInitializer;

    @Test
    void initializesSampleCampusAndDoesNotDuplicateIt() throws Exception {
        assertCounts(1, 3, 8, 13, 12, 1, 4);

        CampusEntity campus = campusRepository.findByCollegeCode(3)
                .orElseThrow();
        assertEquals("M S BIDVE ENGINEERING COLLEGE LATUR", campus.getCampusName());
        assertEquals(3, campus.getBuildings().size());

        LabEntity lab = assertInstanceOf(
                LabEntity.class,
                roomRepository.findByRoomNo(106).orElseThrow());
        assertEquals("DSA", lab.getLabName());
        assertEquals(4, lab.getComputers().size());
        assertEquals(16, lab.getComputers().get(0).getRam());
        assertEquals(512, lab.getComputers().get(0).getStorage());
        assertEquals("i5 intel", lab.getComputers().get(0).getProcessor());

        campusDataInitializer.run(new DefaultApplicationArguments(new String[0]));
        campusDataInitializer.run(new DefaultApplicationArguments(new String[0]));

        assertCounts(1, 3, 8, 13, 12, 1, 4);
    }

    @Test
    void savesAndRetrievesCampusBuildingFloorRoomGraph() {
        CampusEntity campus = new CampusEntity();
        campus.setCampusName("Repository integration test " + UUID.randomUUID());
        campus.setLocation("Test location");
        campus.setStudentCapacity(100);
        campus.setCollegeCode(999);

        BuildingEntity building = new BuildingEntity();
        building.setBuildingName("Test building");
        building.setCampus(campus);

        FloorEntity floor = new FloorEntity();
        floor.setFloorNo(0);
        floor.setBuilding(building);

        ClassroomEntity room = new ClassroomEntity();
        room.setRoomNo(90001);
        room.setLights(4);
        room.setFans(4);
        room.setDoor(1);
        room.setWindow(2);
        room.setCctv(2);
        room.setCapacityOfStudents(40);
        room.setClassName("Test classroom");
        room.setTeachingBoard("White Board");
        room.setProjector(false);
        room.setFloor(floor);
        assertEquals(1, campus.getBuildings().size());
        assertEquals(1, building.getFloors().size());
        assertEquals(1, floor.getRooms().size());
        campusRepository.save(campus);
        entityManager.flush();

        Long campusId = campus.getId();
        Long roomId = room.getId();
        entityManager.clear();

        CampusEntity retrievedCampus = campusRepository.findById(campusId)
                .orElseThrow();
        assertEquals(1, retrievedCampus.getBuildings().size());

        BuildingEntity retrievedBuilding = retrievedCampus.getBuildings().get(0);
        assertEquals("Test building", retrievedBuilding.getBuildingName());
        assertEquals(1, retrievedBuilding.getFloors().size());

        FloorEntity retrievedFloor = retrievedBuilding.getFloors().get(0);
        assertEquals(0, retrievedFloor.getFloorNo());
        assertEquals(1, retrievedFloor.getRooms().size());

        RoomEntity retrievedRoom = retrievedFloor.getRooms().get(0);
        assertInstanceOf(ClassroomEntity.class, retrievedRoom);
        assertEquals(90001, retrievedRoom.getRoomNo());
        assertNotNull(roomRepository.findById(roomId).orElse(null));
    }

    @Test
    void hierarchyForeignKeysAreNotNullableInMySql() {
        assertNotNullable("building_entity", "campus_id");
        assertNotNullable("floor_entity", "building_id");
        assertNotNullable("room_entity", "floor_id");
        assertNotNullable("computer_entity", "lab_id");
        assertUnique("room_entity", "uk_room_entity_room_no");
    }

    private void assertCounts(
            long campuses,
            long buildings,
            long floors,
            long rooms,
            long classrooms,
            long labs,
            long computers) {
        assertEquals(campuses,
                count("select count(c) from CampusEntity c where c.collegeCode = 3"));
        assertEquals(buildings,
                count("select count(b) from BuildingEntity b where b.campus.collegeCode = 3"));
        assertEquals(floors,
                count("select count(f) from FloorEntity f where f.building.campus.collegeCode = 3"));
        assertEquals(rooms,
                count("select count(r) from RoomEntity r where r.floor.building.campus.collegeCode = 3"));
        assertEquals(classrooms,
                count("select count(c) from ClassroomEntity c where c.floor.building.campus.collegeCode = 3"));
        assertEquals(labs,
                count("select count(l) from LabEntity l where l.floor.building.campus.collegeCode = 3"));
        assertEquals(computers,
                count("select count(c) from ComputerEntity c where c.lab.floor.building.campus.collegeCode = 3"));
    }

    private long count(String jpql) {
        return entityManager.createQuery(jpql, Long.class).getSingleResult();
    }

    private void assertNotNullable(String tableName, String columnName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? "
                        + "AND column_name = ? AND is_nullable = 'NO'",
                Integer.class,
                tableName,
                columnName);
        assertEquals(1, count);
    }

    private void assertUnique(String tableName, String indexName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = ? "
                        + "AND index_name = ? AND non_unique = 0",
                Integer.class,
                tableName,
                indexName);
        assertEquals(1, count);
    }
}
