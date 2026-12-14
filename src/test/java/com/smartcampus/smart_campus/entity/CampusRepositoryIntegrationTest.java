package com.smartcampus.smart_campus.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.smartcampus.smart_campus.CampusDataInitializer;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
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
    private ComputerRepository computerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CampusDataInitializer campusDataInitializer;

    @Test
    void initializesSampleCampusAndDoesNotDuplicateIt() throws Exception {
        CampusEntity campus = campusRepository.findByCollegeCode(3)
                .orElseThrow();
        assertEquals("M S BIDVE ENGINEERING COLLEGE LATUR", campus.getCampusName());
        assertEquals(3, campus.getBuildings().size());

        for (int roomNo : List.of(34, 35, 101, 102, 103, 104, 106, 223, 234, 323, 423, 534, 623)) {
            assertNotNull(roomRepository.findByRoomNo(roomNo).orElse(null));
        }

        LabEntity lab = assertInstanceOf(
                LabEntity.class,
                roomRepository.findByRoomNo(106).orElseThrow());
        assertEquals("DSA", lab.getLabName());
        List<ComputerEntity> computers = computerRepository.findAllCurrentlyAllocatedToLab(
                lab.getId(), EquipmentAllocationStatus.ACTIVE);
        assertEquals(4, computers.size());
        assertEquals(List.of(1, 2, 3, 4), computers.stream()
                .map(ComputerEntity::getComputerNO)
                .sorted()
                .toList());
        assertEquals(16, computers.get(0).getRam());
        assertEquals(512, computers.get(0).getStorage());
        assertEquals("i5 intel", computers.get(0).getProcessor());

        List<Long> initialCounts = databaseCounts();
        campusDataInitializer.run(new DefaultApplicationArguments(new String[0]));
        campusDataInitializer.run(new DefaultApplicationArguments(new String[0]));

        assertEquals(initialCounts, databaseCounts());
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
    void hierarchyAndLegacyProjectionForeignKeyNullabilityIsCorrectInMySql() {
        assertNotNullable("building_entity", "campus_id");
        assertNotNullable("floor_entity", "building_id");
        assertNotNullable("room_entity", "floor_id");
        assertNullable("computer_entity", "lab_id");
        assertUnique("room_entity", "uk_room_entity_room_no");
    }

    private List<Long> databaseCounts() {
        return List.of(
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM campus_entity", Long.class),
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM building_entity", Long.class),
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM floor_entity", Long.class),
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM room_entity", Long.class),
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM computer_entity", Long.class));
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

    private void assertNullable(String tableName, String columnName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = ? "
                        + "AND column_name = ? AND is_nullable = 'YES'",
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
