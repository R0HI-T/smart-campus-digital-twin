package com.smartcampus.smart_campus.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class EquipmentAllocationRepositoryIntegrationTest {

    @Autowired
    private EquipmentAllocationRepository allocationRepository;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsAllocationAndRequiredRelationships() {
        LabEntity lab = newLab("Allocation persistence test lab");
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        Instant allocatedAt = Instant.parse("2026-01-01T10:00:00Z");
        EquipmentAllocationEntity allocation = newAllocation(
                equipment, lab, EquipmentAllocationStatus.ACTIVE, allocatedAt, null);

        EquipmentAllocationEntity saved = allocationRepository.saveAndFlush(allocation);
        Long allocationId = saved.getId();
        Long equipmentId = equipment.getId();
        Long labId = lab.getId();
        entityManager.clear();

        EquipmentAllocationEntity retrieved =
                allocationRepository.findById(allocationId).orElseThrow();
        assertEquals(equipmentId, retrieved.getEquipment().getId());
        assertEquals(labId, retrieved.getLab().getId());
        assertEquals(EquipmentAllocationStatus.ACTIVE, retrieved.getStatus());
        assertEquals(EquipmentAllocationSource.API, retrieved.getSource());
        assertEquals(allocatedAt, retrieved.getAllocatedAt());
        assertNull(retrieved.getClosedAt());
        assertEquals(
                equipmentId,
                jdbcTemplate.queryForObject(
                        "SELECT active_equipment_id FROM equipment_allocation WHERE id = ?",
                        Long.class,
                        allocationId));
        assertEquals(
                allocationId,
                allocationRepository.findByEquipment_IdAndStatus(
                                equipmentId, EquipmentAllocationStatus.ACTIVE)
                        .orElseThrow()
                        .getId());
        assertEquals(
                List.of(allocationId),
                allocationRepository.findAllByLab_IdAndStatusOrderByAllocatedAtDescIdDesc(
                                labId, EquipmentAllocationStatus.ACTIVE)
                        .stream()
                        .map(EquipmentAllocationEntity::getId)
                        .toList());
    }

    @Test
    void keepsMultipleClosedAllocationsAndReturnsHistoryAndCurrentLabInventory() {
        LabEntity originalLab = newLab("Allocation history source lab");
        LabEntity destinationLab = newLab("Allocation history test lab");
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        Instant firstAllocatedAt = Instant.parse("2026-01-01T10:00:00Z");
        Instant transferredAt = Instant.parse("2026-02-01T10:00:00Z");
        Instant secondAllocatedAt = Instant.parse("2026-02-01T10:00:01Z");
        Instant returnedAt = Instant.parse("2026-03-01T10:00:00Z");

        EquipmentAllocationEntity returned = allocationRepository.saveAndFlush(newAllocation(
                equipment,
                originalLab,
                EquipmentAllocationStatus.RETURNED,
                firstAllocatedAt,
                returnedAt));
        EquipmentAllocationEntity transferred = allocationRepository.saveAndFlush(newAllocation(
                equipment,
                originalLab,
                EquipmentAllocationStatus.TRANSFERRED,
                secondAllocatedAt,
                transferredAt));
        EquipmentAllocationEntity active = allocationRepository.saveAndFlush(newAllocation(
                equipment,
                destinationLab,
                EquipmentAllocationStatus.ACTIVE,
                returnedAt,
                null));

        assertEquals(
                List.of(active.getId(), transferred.getId(), returned.getId()),
                allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                                equipment.getId())
                        .stream()
                        .map(EquipmentAllocationEntity::getId)
                        .toList());
        assertEquals(
                active.getId(),
                allocationRepository.findByEquipment_IdAndStatus(
                                equipment.getId(), EquipmentAllocationStatus.ACTIVE)
                        .orElseThrow()
                        .getId());
        assertEquals(
                List.of(active.getId()),
                allocationRepository.findAllByLab_IdAndStatusOrderByAllocatedAtDescIdDesc(
                                destinationLab.getId(), EquipmentAllocationStatus.ACTIVE)
                        .stream()
                        .map(EquipmentAllocationEntity::getId)
                        .toList());
        assertEquals(
                List.of(),
                allocationRepository.findAllByLab_IdAndStatusOrderByAllocatedAtDescIdDesc(
                        originalLab.getId(), EquipmentAllocationStatus.ACTIVE));
        assertNull(activeKey(returned.getId()));
        assertNull(activeKey(transferred.getId()));
        assertEquals(equipment.getId(), activeKey(active.getId()));
    }

    @Test
    void databaseRejectsTwoActiveAllocationsForOneEquipment() {
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        LabEntity lab = seededLab();
        allocationRepository.saveAndFlush(newAllocation(
                equipment, lab, EquipmentAllocationStatus.ACTIVE, Instant.now(), null));
        entityManager.clear();

        EquipmentAllocationEntity duplicate = newAllocation(
                equipmentRepository.findById(equipment.getId()).orElseThrow(),
                lab,
                EquipmentAllocationStatus.ACTIVE,
                Instant.now(),
                null);
        assertThrows(
                DataIntegrityViolationException.class,
                () -> allocationRepository.saveAndFlush(duplicate));
    }

    @Test
    void databaseRejectsActiveAllocationWithClosedTimestamp() {
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        EquipmentAllocationEntity invalid = newAllocation(
                equipment,
                seededLab(),
                EquipmentAllocationStatus.ACTIVE,
                Instant.now(),
                Instant.now());

        assertThrows(
                DataIntegrityViolationException.class,
                () -> allocationRepository.saveAndFlush(invalid));
    }

    @Test
    void databaseRejectsClosedAllocationWithoutClosedTimestamp() {
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        EquipmentAllocationEntity invalid = newAllocation(
                equipment,
                seededLab(),
                EquipmentAllocationStatus.RETURNED,
                Instant.now(),
                null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> allocationRepository.saveAndFlush(invalid));
    }

    @Test
    void requiredForeignKeysRestrictDeletingEquipmentAndLab() {
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        LabEntity lab = newLab("Allocation restriction test lab");
        allocationRepository.saveAndFlush(newAllocation(
                equipment, lab, EquipmentAllocationStatus.ACTIVE, Instant.now(), null));
        entityManager.flush();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "DELETE FROM equipment_entity WHERE id = ?", equipment.getId()));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "DELETE FROM room_entity WHERE id = ?", lab.getId()));
        assertEquals(
                2,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.columns "
                                + "WHERE table_schema = DATABASE() "
                                + "AND table_name = 'equipment_allocation' "
                                + "AND column_name IN ('equipment_id', 'lab_id') "
                                + "AND is_nullable = 'NO'",
                        Integer.class));
    }

    @Test
    void generatedKeyAndUniqueIndexExistInMySql() {
        String extra = jdbcTemplate.queryForObject(
                "SELECT extra FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'equipment_allocation' "
                        + "AND column_name = 'active_equipment_id'",
                String.class);
        Integer uniqueIndexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'equipment_allocation' "
                        + "AND index_name = 'uk_allocation_one_active_equipment' "
                        + "AND non_unique = 0",
                Integer.class);

        assertTrue(extra.contains("GENERATED"));
        assertEquals(1, uniqueIndexCount);
        assertEquals(
                2,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.referential_constraints "
                                + "WHERE constraint_schema = DATABASE() "
                                + "AND constraint_name IN "
                                + "('fk_allocation_equipment', 'fk_allocation_lab')",
                        Integer.class));
    }

    @Test
    void allocationPersistenceDoesNotChangeComputerProfilesOrLegacyProjection() {
        LabEntity lab = seededLab();
        List<ComputerSnapshot> before = computerRepository.findAllForEquipmentMigration().stream()
                .map(EquipmentAllocationRepositoryIntegrationTest::snapshot)
                .sorted(Comparator.comparing(ComputerSnapshot::id))
                .toList();
        List<LegacyProjectionSnapshot> legacyProjectionBefore = legacyProjectionSnapshots();

        EquipmentEntity equipment = equipmentRepository.saveAndFlush(newEquipment());
        allocationRepository.saveAndFlush(newAllocation(
                equipment, lab, EquipmentAllocationStatus.ACTIVE, Instant.now(), null));
        entityManager.flush();
        entityManager.clear();

        List<ComputerSnapshot> after = computerRepository.findAllForEquipmentMigration().stream()
                .map(EquipmentAllocationRepositoryIntegrationTest::snapshot)
                .sorted(Comparator.comparing(ComputerSnapshot::id))
                .toList();
        assertEquals(before, after);
        assertEquals(legacyProjectionBefore, legacyProjectionSnapshots());
        assertEquals(4, computerRepository.countCurrentlyAllocatedToLab(
                lab.getId(), EquipmentAllocationStatus.ACTIVE));
    }

    private LabEntity seededLab() {
        return (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
    }

    private LabEntity newLab(String name) {
        LabEntity lab = new LabEntity();
        lab.setRoomNo(uniqueRoomNumber());
        lab.setLabName(name);
        lab.setCapacityOfStudents(10);
        lab.setFloor(seededLab().getFloor());
        return roomRepository.saveAndFlush(lab);
    }

    private static EquipmentEntity newEquipment() {
        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag("ALLOC-" + UUID.randomUUID());
        equipment.setCategory(EquipmentCategory.PROJECTOR);
        equipment.setEquipmentName("Allocation integration test projector");
        equipment.setStatus(EquipmentStatus.OPERATIONAL);
        return equipment;
    }

    private static EquipmentAllocationEntity newAllocation(
            EquipmentEntity equipment,
            LabEntity lab,
            EquipmentAllocationStatus status,
            Instant allocatedAt,
            Instant closedAt) {
        EquipmentAllocationEntity allocation = new EquipmentAllocationEntity();
        allocation.setEquipment(equipment);
        allocation.setLab(lab);
        allocation.setStatus(status);
        allocation.setAllocatedAt(allocatedAt);
        allocation.setClosedAt(closedAt);
        allocation.setSource(EquipmentAllocationSource.API);
        return allocation;
    }

    private static ComputerSnapshot snapshot(ComputerEntity computer) {
        return new ComputerSnapshot(
                computer.getId(),
                computer.getComputerNO(),
                computer.getRam(),
                computer.getStorage(),
                computer.getProcessor(),
                computer.getEquipment().getId());
    }

    private List<LegacyProjectionSnapshot> legacyProjectionSnapshots() {
        return jdbcTemplate.query(
                "SELECT id, lab_id FROM computer_entity ORDER BY id",
                (resultSet, rowNumber) -> {
                    long labId = resultSet.getLong("lab_id");
                    return new LegacyProjectionSnapshot(
                            resultSet.getLong("id"),
                            resultSet.wasNull() ? null : labId);
                });
    }

    private Long activeKey(Long allocationId) {
        return jdbcTemplate.queryForObject(
                "SELECT active_equipment_id FROM equipment_allocation WHERE id = ?",
                Long.class,
                allocationId);
    }

    private static int uniqueRoomNumber() {
        return 800_000 + (int) (Math.random() * 100_000);
    }

    private record ComputerSnapshot(
            Long id,
            int computerNumber,
            int ram,
            int storage,
            String processor,
            Long equipmentId) {
    }

    private record LegacyProjectionSnapshot(Long computerId, Long legacyLabId) {
    }
}
