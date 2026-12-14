package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import com.smartcampus.smart_campus.entity.ClassroomEntity;
import com.smartcampus.smart_campus.entity.CampusEntity;
import com.smartcampus.smart_campus.entity.CampusRepository;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.FloorEntity;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
class RoomApiIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private CampusRepository campusRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void roomEndpointsUseMySqlAndPreserveDashboardContract() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        Map<String, Object> defaultLocation = jdbcTemplate.queryForMap(
                "SELECT f.floor_no AS floorNo, b.building_name AS buildingName "
                        + "FROM campus_entity c "
                        + "JOIN building_entity b ON b.campus_id = c.id "
                        + "JOIN floor_entity f ON f.building_id = b.id "
                        + "WHERE c.college_code = 3 ORDER BY b.id, f.id LIMIT 1");
        try {
            String initialRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(initialRooms, 101, "type", "Classroom");
            assertJsonValue(initialRooms, 101, "roomType", "CLASSROOM");
            assertJsonValue(initialRooms, 101, "doors", 1);
            assertJsonValue(initialRooms, 101, "windows", 5);
            assertJsonValue(initialRooms, 101, "cctvs", 2);
            assertJsonValue(initialRooms, 101, "projector", true);
            assertJsonValue(initialRooms, 101, "capacity", 60);
            assertJsonValue(initialRooms, 101, "building", "Under Graduation (UG Building)");
            assertJsonValue(initialRooms, 101, "floorNo", 1);
            assertJsonValue(initialRooms, 106, "type", "Lab");
            assertJsonValue(initialRooms, 106, "roomType", "LAB");
            assertJsonValue(initialRooms, 106, "labName", "DSA");
            assertJsonValue(initialRooms, 106, "computers", 4);

            MvcResult created = mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, null, 40, "API Test Classroom")))
                    .andExpect(status().isCreated())
                    .andReturn();
            assertTrue(created.getResponse().getContentAsString()
                    .contains("Classroom " + roomNo + " added successfully!"));
            assertTrue(roomRepository.existsByRoomNo(roomNo));

            MvcResult duplicate = mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, null, 40, "API Test Classroom")))
                    .andExpect(status().isConflict())
                    .andReturn();
            assertErrorResponse(
                    duplicate.getResponse().getContentAsString(),
                    409,
                    "Conflict",
                    "/api/rooms");

            MvcResult missingRoomNumber = mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(null, null, 40, "Missing Room Number")))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorResponse(
                    missingRoomNumber.getResponse().getContentAsString(),
                    400,
                    "Bad Request",
                    "/api/rooms");

            mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, null, 55, "Updated API Classroom")))
                    .andExpect(status().isOk())
                    .andExpect(result -> assertEquals(
                            "Classroom " + roomNo + " updated successfully!",
                            result.getResponse().getContentAsString()));

            String afterUpdate = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(afterUpdate, roomNo, "capacity", 55);
            assertJsonValue(afterUpdate, roomNo, "className", "Updated API Classroom");
            assertJsonValue(afterUpdate, roomNo, "doors", 3);
            assertJsonValue(afterUpdate, roomNo, "windows", 4);
            assertJsonValue(afterUpdate, roomNo, "cctvs", 1);
            assertJsonValue(afterUpdate, roomNo, "building", defaultLocation.get("buildingName"));
            assertJsonValue(
                    afterUpdate,
                    roomNo,
                    "floorNo",
                    ((Number) defaultLocation.get("floorNo")).intValue());

            MvcResult invalidCapacity = mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, null, 0, "Invalid Capacity")))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorResponse(
                    invalidCapacity.getResponse().getContentAsString(),
                    400,
                    "Bad Request",
                    path);

            MvcResult missingUpdate = mockMvc.perform(put("/api/rooms/1999999999")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(1999999999, null, 55, "Missing Classroom")))
                    .andExpect(status().isNotFound())
                    .andReturn();
            assertErrorResponse(
                    missingUpdate.getResponse().getContentAsString(),
                    404,
                    "Not Found",
                    "/api/rooms/1999999999");

            MvcResult unsupportedUpdate = mockMvc.perform(put("/api/rooms/106")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(106, null, 55, "Lab Update")))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorResponse(
                    unsupportedUpdate.getResponse().getContentAsString(),
                    400,
                    "Bad Request",
                    "/api/rooms/106");

            MvcResult unsupportedMethod = mockMvc.perform(patch("/api/rooms/101"))
                    .andExpect(status().isMethodNotAllowed())
                    .andReturn();
            assertErrorResponse(
                    unsupportedMethod.getResponse().getContentAsString(),
                    405,
                    "Method Not Allowed",
                    "/api/rooms/101");

            MvcResult deleted = mockMvc.perform(delete(path))
                    .andExpect(status().isOk())
                    .andReturn();
            assertTrue(deleted.getResponse().getContentAsString()
                    .contains("Room " + roomNo + " deleted successfully!"));
            assertTrue(!roomRepository.existsByRoomNo(roomNo));

            MvcResult missingDelete = mockMvc.perform(delete(path))
                    .andExpect(status().isNotFound())
                    .andReturn();
            assertErrorResponse(
                    missingDelete.getResponse().getContentAsString(),
                    404,
                    "Not Found",
                    path);

            String finalRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(finalRooms, 106, "computers", 4);
            assertTrue(roomRepository.findByRoomNo(roomNo).isEmpty());
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    void roomCreationCanTargetAnExistingFloor() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        Long floorId = jdbcTemplate.queryForObject(
                "SELECT id FROM floor_entity WHERE id <> "
                        + "(SELECT floor_id FROM room_entity WHERE room_no = 101) "
                        + "ORDER BY id DESC LIMIT 1",
                Long.class);
        Map<String, Object> location = jdbcTemplate.queryForMap(
                "SELECT f.floor_no AS floorNo, b.building_name AS buildingName "
                        + "FROM floor_entity f JOIN building_entity b ON b.id = f.building_id "
                        + "WHERE f.id = ?",
                floorId);
        try {
            mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, floorId, 40, "Floor Selected Classroom")))
                    .andExpect(status().isCreated());

            String rooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(rooms, roomNo, "floorNo", ((Number) location.get("floorNo")).intValue());
            assertJsonValue(rooms, roomNo, "building", location.get("buildingName"));
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    void roomCreationRejectsNonexistentFloorIds() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(
                                uniqueRoomNumber(),
                                Long.MAX_VALUE,
                                40,
                                "Invalid Floor Classroom")))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorResponse(
                result.getResponse().getContentAsString(),
                404,
                "Not Found",
                "/api/rooms");
    }

    @Test
    void roomNumberCanRemainUnchangedDuringUpdate() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        try {
            createRoom(roomNo);

            mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, null, 45, "Unchanged Number Classroom")))
                    .andExpect(status().isOk());

            String rooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(rooms, roomNo, "roomNo", roomNo);
            assertJsonValue(rooms, roomNo, "className", "Unchanged Number Classroom");
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    void roomNumberCanBeChangedToAnUnusedNumber() throws Exception {
        int oldRoomNo = uniqueRoomNumber();
        int newRoomNo = uniqueRoomNumber();
        String oldPath = "/api/rooms/" + oldRoomNo;
        String newPath = "/api/rooms/" + newRoomNo;
        try {
            createRoom(oldRoomNo);

            MvcResult update = mockMvc.perform(put(oldPath)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(newRoomNo, null, 50, "Changed Number Classroom")))
                    .andExpect(status().isOk())
                    .andReturn();
            assertEquals(
                    "Classroom " + newRoomNo + " updated successfully!",
                    update.getResponse().getContentAsString());
            assertTrue(roomRepository.findByRoomNo(oldRoomNo).isEmpty());
            assertTrue(roomRepository.findByRoomNo(newRoomNo).isPresent());

            String rooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(rooms, newRoomNo, "roomNo", newRoomNo);
            assertJsonValue(rooms, newRoomNo, "className", "Changed Number Classroom");
        } finally {
            mockMvc.perform(delete(oldPath));
            mockMvc.perform(delete(newPath));
        }
    }

    @Test
    void roomNumberChangeToOneAlreadyInUseReturnsConflict() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        try {
            createRoom(roomNo);

            MvcResult result = mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(101, null, 50, "Duplicate Number Classroom")))
                    .andExpect(status().isConflict())
                    .andReturn();
            assertErrorResponse(
                    result.getResponse().getContentAsString(),
                    409,
                    "Conflict",
                    path);
            assertTrue(roomRepository.findByRoomNo(roomNo).isPresent());
            assertTrue(roomRepository.findByRoomNo(101).isPresent());
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    void updateWithNonexistentPathRoomNumberReturnsNotFound() throws Exception {
        int nonexistentRoomNo = uniqueRoomNumber();
        int requestedRoomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + nonexistentRoomNo;
        MvcResult result = mockMvc.perform(put(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(requestedRoomNo, null, 50, "Missing Source Classroom")))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorResponse(
                result.getResponse().getContentAsString(),
                404,
                "Not Found",
                path);
        assertTrue(roomRepository.findByRoomNo(requestedRoomNo).isEmpty());
    }

    @Test
    void updateRequiresPositiveRoomNumber() throws Exception {
        String path = "/api/rooms/101";
        MvcResult missingRoomNumber = mockMvc.perform(put(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(null, null, 50, "Missing New Room Number")))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertErrorResponse(
                missingRoomNumber.getResponse().getContentAsString(),
                400,
                "Bad Request",
                path);

        MvcResult nonPositiveRoomNumber = mockMvc.perform(put(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(0, null, 50, "Invalid New Room Number")))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertErrorResponse(
                nonPositiveRoomNumber.getResponse().getContentAsString(),
                400,
                "Bad Request",
                path);
    }

    @Test
    void roomTypeCanBeCreatedEditedAndRead() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        try {
            mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    roomNo,
                                    null,
                                    40,
                                    "Room Type Test",
                                    "SEMINAR_HALL")))
                    .andExpect(status().isCreated());

            String createdRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(createdRooms, roomNo, "roomType", "SEMINAR_HALL");
            assertJsonValue(createdRooms, roomNo, "type", "Classroom");

            mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    roomNo,
                                    null,
                                    40,
                                    "Room Type Test",
                                    null)))
                    .andExpect(status().isOk());
            String legacyUpdatedRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(legacyUpdatedRooms, roomNo, "roomType", "SEMINAR_HALL");

            mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    roomNo,
                                    null,
                                    40,
                                    "Room Type Test",
                                    "LIBRARY")))
                    .andExpect(status().isOk());

            String updatedRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(updatedRooms, roomNo, "roomType", "LIBRARY");
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    void roomTypeDefaultsForLegacyRequestsAndRejectsUnknownValues() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        try {
            mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(roomNo, null, 40, "Legacy Room Type", null)))
                    .andExpect(status().isCreated());

            String rooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(rooms, roomNo, "roomType", "CLASSROOM");

            MvcResult invalidType = mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    uniqueRoomNumber(),
                                    null,
                                    40,
                                    "Invalid Room Type",
                                    "NOT_A_ROOM_TYPE")))
                    .andExpect(status().isBadRequest())
                    .andReturn();
            assertErrorResponse(
                    invalidType.getResponse().getContentAsString(),
                    400,
                    "Bad Request",
                    "/api/rooms");
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    void roomNamesContainingMarkupRemainLiteralApiData() throws Exception {
        int roomNo = uniqueRoomNumber();
        String path = "/api/rooms/" + roomNo;
        String maliciousMarkup = "<img src=x onerror=alert(1)>";
        String updatedMarkup = "<svg/onload=alert(2)>";

        try {
            mockMvc.perform(post("/api/rooms")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    roomNo, null, 40, maliciousMarkup)))
                    .andExpect(status().isCreated());

            String createdRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(createdRooms, roomNo, "className", maliciousMarkup);

            mockMvc.perform(put(path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    roomNo, null, 40, updatedMarkup)))
                    .andExpect(status().isOk());

            String updatedRooms = mockMvc.perform(get("/api/rooms"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertJsonValue(updatedRooms, roomNo, "className", updatedMarkup);
        } finally {
            mockMvc.perform(delete(path));
        }
    }

    @Test
    @Transactional
    void databaseRejectsDuplicateRoomNumbers() {
        RoomEntity existingRoom = roomRepository.findByRoomNo(101).orElseThrow();
        ClassroomEntity duplicate = new ClassroomEntity();
        duplicate.setRoomNo(101);
        duplicate.setFloor(existingRoom.getFloor());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> roomRepository.saveAndFlush(duplicate));
    }

    @Test
    void databaseConstraintViolationsReturnConflictResponses() throws Exception {
        MockMvc constraintMvc = MockMvcBuilders
                .standaloneSetup(new ConstraintFailureController())
                .setControllerAdvice(new RoomApiExceptionHandler())
                .build();
        MvcResult result = constraintMvc.perform(get("/test/database-constraint"))
                .andExpect(status().isConflict())
                .andReturn();
        assertErrorResponse(
                result.getResponse().getContentAsString(),
                409,
                "Conflict",
                "/test/database-constraint");
    }

    @Test
    @Transactional
    void deletingLabAlsoDeletesItsComputersWithoutChangingSeededLab() throws Exception {
        int roomNo = uniqueRoomNumber();
        CampusEntity campus = campusRepository.findByCollegeCode(3).orElseThrow();
        FloorEntity floor = campus.getBuildings().get(0).getFloors().get(0);

        LabEntity lab = new LabEntity();
        lab.setRoomNo(roomNo);
        lab.setLights(2);
        lab.setFans(2);
        lab.setDoor(1);
        lab.setWindow(2);
        lab.setCctv(1);
        lab.setLabName("Temporary API test lab");
        lab.setCapacityOfStudents(10);
        lab.setFloor(floor);

        ComputerEntity computer = new ComputerEntity();
        computer.setComputerNO(9001);
        computer.setRam(8);
        computer.setStorage(256);
        computer.setProcessor("Test processor");
        computer.setLab(lab);
        lab.setComputers(java.util.List.of(computer));
        roomRepository.save(lab);
        entityManager.flush();
        entityManager.clear();

        Long labId = lab.getId();
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM computer_entity WHERE lab_id = ?",
                Long.class,
                labId));

        mockMvc.perform(delete("/api/rooms/" + roomNo))
                .andExpect(status().isOk());

        entityManager.flush();
        entityManager.clear();
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM room_entity WHERE room_no = ?",
                Long.class,
                roomNo));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM computer_entity WHERE lab_id = ?",
                Long.class,
                labId));
        assertInstanceOf(LabEntity.class, roomRepository.findByRoomNo(106).orElseThrow());
    }

    private void assertJsonValue(String json, int roomNo, String field, Object expected) {
        List<?> rooms = assertInstanceOf(List.class, JsonPath.read(json, "$"));
        for (Object candidate : rooms) {
            if (candidate instanceof Map<?, ?> room
                    && room.get("roomNo") instanceof Number number
                    && number.intValue() == roomNo) {
                assertTrue(room.containsKey(field), "Missing JSON field " + field);
                assertEquals(
                        expected,
                        room.get(field),
                        "Unexpected JSON value for room " + roomNo + "." + field);
                return;
            }
        }
        throw new AssertionError("No JSON room entry found for roomNo " + roomNo);
    }

    private void createRoom(int roomNo) throws Exception {
        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(roomNo, null, 40, "Temporary Classroom")))
                .andExpect(status().isCreated());
    }

    private int uniqueRoomNumber() {
        int roomNo;
        do {
            roomNo = 1_000_000_000 + Math.abs(UUID.randomUUID().hashCode() % 1_000_000_000);
        } while (roomRepository.existsByRoomNo(roomNo));
        return roomNo;
    }

    private String requestJson(Integer roomNo, Long floorId, int capacity, String className) {
        return requestJson(roomNo, floorId, capacity, className, "CLASSROOM");
    }

    private String requestJson(
            Integer roomNo,
            Long floorId,
            int capacity,
            String className,
            String roomType) {
        String roomNumber = roomNo == null ? "" : "\"roomNo\":" + roomNo + ",";
        String location = floorId == null ? "" : "\"floorId\":" + floorId + ",";
        String type = roomType == null ? "" : "\"roomType\":\"" + roomType + "\",";
        return "{" + roomNumber + location + type
                + "\"capacity\":" + capacity + ","
                + "\"className\":\"" + className + "\","
                + "\"teachingBoard\":\"White Board\","
                + "\"lights\":4,"
                + "\"fans\":4,"
                + "\"doors\":3,"
                + "\"windows\":4,"
                + "\"cctvs\":1,"
                + "\"projector\":false}";
    }

    private void assertErrorResponse(
            String body,
            int statusCode,
            String error,
            String path) {
        Map<?, ?> fields = assertInstanceOf(Map.class, JsonPath.read(body, "$"));
        assertEquals(
                Set.of("timestamp", "status", "error", "message", "path"),
                fields.keySet());
        assertTrue(fields.get("timestamp") instanceof String);
        assertEquals(statusCode, fields.get("status"));
        assertEquals(error, fields.get("error"));
        assertTrue(fields.get("message") instanceof String);
        assertEquals(path, fields.get("path"));
    }

    @RestController
    static class ConstraintFailureController {

        @GetMapping("/test/database-constraint")
        public void fail() {
            throw new DataIntegrityViolationException("simulated database constraint failure");
        }
    }
}
