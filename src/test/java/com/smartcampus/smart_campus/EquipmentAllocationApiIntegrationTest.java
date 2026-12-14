package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.jayway.jsonpath.JsonPath;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class EquipmentAllocationApiIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private EquipmentAllocationRepository allocationRepository;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    @Transactional
    void assignsOperationalEquipmentAndRejectsDuplicateActiveAllocation() throws Exception {
        LabEntity lab = newLab("Assignment API test lab");
        EquipmentEntity equipment = saveEquipment(EquipmentStatus.OPERATIONAL);

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations", equipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(lab.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.equipmentId").value(equipment.getId()))
                .andExpect(jsonPath("$.labId").value(lab.getId()))
                .andExpect(jsonPath("$.allocationStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.source").value("API"));

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations", equipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(lab.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.path")
                        .value("/api/equipment/" + equipment.getId() + "/allocations"));
    }

    @Test
    @Transactional
    void rejectsUnknownEquipmentAndInvalidDestinationRooms() throws Exception {
        EquipmentEntity unknownEquipment = saveEquipment(EquipmentStatus.UNKNOWN);
        EquipmentEntity operationalEquipment = saveEquipment(EquipmentStatus.OPERATIONAL);
        Long classroomId = roomRepository.findByRoomNo(101).orElseThrow().getId();

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations",
                                unknownEquipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(roomRepository.findByRoomNo(106).orElseThrow().getId())))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations",
                                operationalEquipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(classroomId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations", 999999999L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(classroomId)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations",
                                operationalEquipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(999999999L)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations",
                                operationalEquipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labId\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations/transfer",
                                operationalEquipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(roomRepository.findByRoomNo(106).orElseThrow().getId())))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations/return",
                        operationalEquipment.getId()))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    void transferReturnAndRoomCountsFollowAllocationHistory() throws Exception {
        LabEntity sourceLab = newLab("Allocation API source lab");
        LabEntity destinationLab = newLab("Allocation API destination lab");
        EquipmentEntity equipment = saveEquipment(EquipmentStatus.OPERATIONAL);
        ComputerEntity computer = new ComputerEntity();
        computer.setComputerNO(99701);
        computer.setProcessor("API test processor");
        computer.setRam(8);
        computer.setStorage(256);
        computer.setEquipment(equipment);
        computerRepository.saveAndFlush(computer);
        Long legacyLabId = legacyLabId(computer.getId());
        assertNull(legacyLabId);
        assertRoomComputerCount(sourceLab.getRoomNo(), 0);
        assertRoomComputerCount(destinationLab.getRoomNo(), 0);

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations", equipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(sourceLab.getId())))
                .andExpect(status().isCreated());
        assertRoomComputerCount(sourceLab.getRoomNo(), 1);
        assertEquals(legacyLabId, legacyLabId(computer.getId()));

        mockMvc.perform(get("/api/equipment/{equipmentId}/allocations/current", equipment.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labId").value(sourceLab.getId()))
                .andExpect(jsonPath("$.allocationStatus").value("ACTIVE"));
        mockMvc.perform(get("/api/labs/{labId}/equipment", sourceLab.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].equipmentId").value(equipment.getId()));

        mockMvc.perform(post(
                                "/api/equipment/{equipmentId}/allocations/transfer",
                                equipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(destinationLab.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.labId").value(destinationLab.getId()))
                .andExpect(jsonPath("$.allocationStatus").value("ACTIVE"));

        assertRoomComputerCount(sourceLab.getRoomNo(), 0);
        assertRoomComputerCount(destinationLab.getRoomNo(), 1);
        assertEquals(legacyLabId, legacyLabId(computer.getId()));
        assertEquals(2, allocationRepository
                .findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(equipment.getId())
                .size());
        EquipmentAllocationEntity transferred = allocationRepository
                .findByEquipment_IdAndStatus(
                        equipment.getId(), EquipmentAllocationStatus.TRANSFERRED)
                .orElseThrow();
        assertNotNull(transferred.getClosedAt());
        mockMvc.perform(get("/api/labs/{labId}/equipment", destinationLab.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].equipmentId").value(equipment.getId()));

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations/transfer",
                                equipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(destinationLab.getId())))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations/return", equipment.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allocationStatus").value("RETURNED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());

        assertRoomComputerCount(destinationLab.getRoomNo(), 0);
        assertEquals(legacyLabId, legacyLabId(computer.getId()));
        mockMvc.perform(get("/api/equipment/{equipmentId}/allocations/current", equipment.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/equipment/{equipmentId}/allocations", equipment.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].allocationStatus").value("RETURNED"))
                .andExpect(jsonPath("$[1].allocationStatus").value("TRANSFERRED"));
        mockMvc.perform(get("/api/labs/{labId}/equipment", destinationLab.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @Transactional
    void deletionIsBlockedAfterAllocationHistoryExists() throws Exception {
        LabEntity lab = newLab("Deletion guard lab");
        EquipmentEntity equipment = saveEquipment(EquipmentStatus.OPERATIONAL);

        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations", equipment.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(lab.getId())))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/equipment/{equipmentId}/allocations/return", equipment.getId()))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/equipment/{equipmentId}", equipment.getId()))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/rooms/{roomNo}", lab.getRoomNo()))
                .andExpect(status().isConflict());
        assertTrue(equipmentRepository.existsById(equipment.getId()));
        assertTrue(roomRepository.existsById(lab.getId()));
        assertEquals(1, allocationRepository
                .findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(equipment.getId())
                .size());
    }

    @Test
    void equipmentAndLabWithoutHistoryCanBeDeleted() throws Exception {
        LabEntity lab = newLab("Deletion without history lab");
        EquipmentEntity equipment = saveEquipment(EquipmentStatus.UNKNOWN);

        mockMvc.perform(delete("/api/equipment/{equipmentId}", equipment.getId()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/rooms/{roomNo}", lab.getRoomNo()))
                .andExpect(status().isOk());
        entityManager.clear();
        assertFalse(equipmentRepository.existsById(equipment.getId()));
        assertFalse(roomRepository.existsById(lab.getId()));
    }

    private LabEntity newLab(String name) {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity lab = new LabEntity();
            lab.setRoomNo(uniqueRoomNumber());
            lab.setLabName(name);
            lab.setCapacityOfStudents(20);
            lab.setFloor(seededLab.getFloor());
            return roomRepository.saveAndFlush(lab);
        });
    }

    private EquipmentEntity saveEquipment(EquipmentStatus status) {
        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag("API-" + UUID.randomUUID());
        equipment.setCategory(EquipmentCategory.COMPUTER);
        equipment.setEquipmentName("Allocation API equipment");
        equipment.setStatus(status);
        return equipmentRepository.saveAndFlush(equipment);
    }

    private static String request(Long labId) {
        return "{\"labId\":" + labId + "}";
    }

    private Long legacyLabId(Long computerId) {
        return jdbcTemplate.queryForObject(
                "SELECT lab_id FROM computer_entity WHERE id = ?",
                Long.class,
                computerId);
    }

    private void assertRoomComputerCount(int roomNo, int expectedCount) throws Exception {
        String response = mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        List<Map<String, Object>> rooms = JsonPath.read(response, "$");
        Map<String, Object> lab = rooms.stream()
                .filter(room -> ((Number) room.get("roomNo")).intValue() == roomNo)
                .findFirst()
                .orElseThrow();
        assertEquals(expectedCount, ((Number) lab.get("computers")).intValue());
    }

    private static int uniqueRoomNumber() {
        return 800_000 + (int) (Math.random() * 100_000);
    }
}
