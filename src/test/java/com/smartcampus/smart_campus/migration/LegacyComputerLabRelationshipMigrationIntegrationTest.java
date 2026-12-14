package com.smartcampus.smart_campus.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartcampus.smart_campus.EquipmentAllocationService;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerEntity;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerRepository;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class LegacyComputerLabRelationshipMigrationIntegrationTest {

    private static final String TEST_FK = "fk_stage34b_test_computer_lab";
    private static final String TEST_INDEX = "idx_stage34b_test_computer_lab";

    @Autowired
    private LegacyComputerLabRelationshipMigrationService migrationService;

    @Autowired
    private EquipmentAllocationService allocationService;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private EquipmentAllocationRepository allocationRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ApplicationMigrationMarkerRepository markerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Test
    void populatedDatabaseMigrationDiscoversNamesAndPreservesCurrentAndReturnedHistory() {
        Fixture fixture = createFixture();
        Instant oldMarkerTime = removeMigrationMarker();
        try {
            addLegacyColumnAndPopulateFromActiveAllocations();
            List<ComputerSnapshot> computersBefore = computerSnapshots();
            List<AllocationSnapshot> allocationsBefore = allocationSnapshots();
            long equipmentCountBefore = equipmentRepository.count();

            LegacyComputerLabRelationshipMigrationService.MigrationResult result =
                    migrationService.migrate();

            assertTrue(result.columnDropped());
            assertFalse(result.alreadyApplied());
            assertEquals(List.of(TEST_FK), result.foreignKeysDropped());
            assertEquals(List.of(TEST_INDEX), result.indexesDropped());
            assertTrue(result.executedSql().contains("DROP FOREIGN KEY `" + TEST_FK + "`"));
            assertTrue(result.executedSql().contains("DROP INDEX `" + TEST_INDEX + "`"));
            assertTrue(result.executedSql().contains("DROP COLUMN `lab_id`"));
            assertEquals(computersBefore, computerSnapshots());
            assertEquals(allocationsBefore, allocationSnapshots());
            assertEquals(equipmentCountBefore, equipmentRepository.count());
            assertColumnAbsent();
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() AND table_name = 'computer_entity' "
                            + "AND index_name = ?",
                    Integer.class,
                    TEST_INDEX));
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.referential_constraints "
                            + "WHERE constraint_schema = DATABASE() AND constraint_name = ?",
                    Integer.class,
                    TEST_FK));
            assertPreservedAllocationSchema();
            assertTrue(markerRepository.existsById(
                    LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY));

            assertEquals(2, allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                    fixture.transferredEquipmentId()).size());
            assertEquals(EquipmentAllocationStatus.TRANSFERRED,
                    allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                            fixture.transferredEquipmentId()).get(1).getStatus());
            assertTrue(allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                            fixture.returnedEquipmentId()).stream()
                    .allMatch(allocation -> allocation.getStatus()
                            == EquipmentAllocationStatus.RETURNED));
            assertFalse(allocationRepository.existsByEquipment_IdAndStatus(
                    fixture.returnedEquipmentId(), EquipmentAllocationStatus.ACTIVE));

            LegacyComputerLabRelationshipMigrationService.MigrationResult repeated =
                    migrationService.migrate();
            assertTrue(repeated.alreadyApplied());
            assertFalse(repeated.columnDropped());
            assertEquals(computersBefore, computerSnapshots());
            assertEquals(allocationsBefore, allocationSnapshots());
        } finally {
            dropTestColumnIfPresent();
            if (!markerRepository.existsById(
                    LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY)) {
                restoreMigrationMarker(oldMarkerTime);
            }
            cleanup(fixture);
        }
    }

    @Test
    void refusesToDropColumnWhenComputerEquipmentAssociationIsInvalid() {
        ComputerEntity computer = computerRepository.saveAndFlush(newUnassociatedComputer());
        Instant oldMarkerTime = removeMigrationMarker();
        try {
            addLegacyColumnAndPopulateFromActiveAllocations();
            IllegalStateException failure = assertThrows(
                    IllegalStateException.class,
                    () -> migrationService.migrate());

            assertTrue(failure.getMessage().contains("no persisted equipment association"));
            assertColumnPresent();
            assertFalse(markerRepository.existsById(
                    LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY));
        } finally {
            dropTestColumnIfPresent();
            computerRepository.deleteById(computer.getId());
            restoreMigrationMarker(oldMarkerTime);
        }
    }

    @Test
    void refusesToDropColumnWhenComputerEquipmentCategoryIsNotComputer() {
        EquipmentEntity other = new EquipmentEntity();
        other.setAssetTag("STAGE34B-INVALID-" + UUID.randomUUID());
        other.setCategory(EquipmentCategory.OTHER);
        other.setEquipmentName("Invalid computer association test");
        other.setStatus(EquipmentStatus.UNKNOWN);
        equipmentRepository.saveAndFlush(other);
        ComputerEntity computer = newComputer(other);
        computer.setComputerNO(99113);
        computerRepository.saveAndFlush(computer);
        Instant oldMarkerTime = removeMigrationMarker();
        try {
            addLegacyColumnAndPopulateFromActiveAllocations();
            IllegalStateException failure = assertThrows(
                    IllegalStateException.class,
                    () -> migrationService.migrate());

            assertTrue(failure.getMessage().contains("is not category COMPUTER"));
            assertColumnPresent();
            assertFalse(markerRepository.existsById(
                    LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY));
        } finally {
            dropTestColumnIfPresent();
            computerRepository.deleteById(computer.getId());
            equipmentRepository.deleteById(other.getId());
            restoreMigrationMarker(oldMarkerTime);
        }
    }

    private Fixture createFixture() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = roomRepository.findByRoomNo(106)
                    .map(LabEntity.class::cast)
                    .orElseThrow();
            LabEntity destination = newLab(seededLab, "Stage 3.4B transfer destination");
            LabEntity returnedLab = newLab(seededLab, "Stage 3.4B return lab");

            ComputerFixture transferred = createComputerFixture(99110);
            ComputerFixture returned = createComputerFixture(99111);

            allocationService.assign(transferred.equipmentId(), seededLab.getId());
            allocationService.transfer(transferred.equipmentId(), destination.getId());
            allocationService.assign(returned.equipmentId(), returnedLab.getId());
            allocationService.returnEquipment(returned.equipmentId());

            return new Fixture(
                    transferred.computerId(),
                    transferred.equipmentId(),
                    returned.computerId(),
                    returned.equipmentId(),
                    destination.getId(),
                    returnedLab.getId());
        });
    }

    private ComputerFixture createComputerFixture(int number) {
        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag("STAGE34B-" + UUID.randomUUID());
        equipment.setCategory(EquipmentCategory.COMPUTER);
        equipment.setEquipmentName("Stage 3.4B migration test computer");
        equipment.setStatus(EquipmentStatus.OPERATIONAL);
        equipmentRepository.saveAndFlush(equipment);

        ComputerEntity computer = newComputer(equipment);
        computer.setComputerNO(number);
        computerRepository.saveAndFlush(computer);
        return new ComputerFixture(computer.getId(), equipment.getId());
    }

    private ComputerEntity newUnassociatedComputer() {
        ComputerEntity computer = new ComputerEntity();
        computer.setComputerNO(99112);
        computer.setRam(8);
        computer.setStorage(256);
        computer.setProcessor("Unassociated test computer");
        return computer;
    }

    private ComputerEntity newComputer(EquipmentEntity equipment) {
        ComputerEntity computer = new ComputerEntity();
        computer.setComputerNO(99110);
        computer.setRam(8);
        computer.setStorage(256);
        computer.setProcessor("Stage 3.4B test computer");
        computer.setEquipment(equipment);
        return computer;
    }

    private LabEntity newLab(LabEntity basedOn, String name) {
        LabEntity lab = new LabEntity();
        lab.setRoomNo(920_000 + (int) (Math.random() * 70_000));
        lab.setLabName(name);
        lab.setCapacityOfStudents(8);
        lab.setFloor(basedOn.getFloor());
        return roomRepository.saveAndFlush(lab);
    }

    private void addLegacyColumnAndPopulateFromActiveAllocations() {
        assertColumnAbsent();
        jdbcTemplate.execute(
                "ALTER TABLE `computer_entity` ADD COLUMN `lab_id` BIGINT NULL, "
                        + "ADD INDEX `" + TEST_INDEX + "` (`lab_id`), "
                        + "ADD CONSTRAINT `" + TEST_FK + "` "
                        + "FOREIGN KEY (`lab_id`) REFERENCES `room_entity` (`id`)");
        jdbcTemplate.update(
                "UPDATE computer_entity computer "
                        + "JOIN equipment_allocation allocation "
                        + "ON allocation.equipment_id = computer.equipment_id "
                        + "AND allocation.allocation_status = 'ACTIVE' "
                        + "SET computer.lab_id = allocation.lab_id");
    }

    private Instant removeMigrationMarker() {
        return transactionTemplate.execute(status -> {
            Instant appliedAt = markerRepository
                    .findById(LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY)
                    .map(ApplicationMigrationMarkerEntity::getAppliedAt)
                    .orElse(null);
            markerRepository.deleteById(
                    LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY);
            markerRepository.flush();
            return appliedAt;
        });
    }

    private void restoreMigrationMarker(Instant appliedAt) {
        if (appliedAt == null) {
            return;
        }
        transactionTemplate.executeWithoutResult(status ->
                markerRepository.saveAndFlush(new ApplicationMigrationMarkerEntity(
                        LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY,
                        appliedAt)));
    }

    private List<ComputerSnapshot> computerSnapshots() {
        return jdbcTemplate.query(
                "SELECT id, equipment_id FROM computer_entity ORDER BY id",
                (resultSet, rowNumber) -> new ComputerSnapshot(
                        resultSet.getLong("id"),
                        resultSet.getObject("equipment_id", Long.class)));
    }

    private List<AllocationSnapshot> allocationSnapshots() {
        return jdbcTemplate.query(
                "SELECT id, equipment_id, lab_id, allocation_status, allocated_at, "
                        + "closed_at, allocation_source FROM equipment_allocation ORDER BY id",
                (resultSet, rowNumber) -> new AllocationSnapshot(
                        resultSet.getLong("id"),
                        resultSet.getLong("equipment_id"),
                        resultSet.getLong("lab_id"),
                        resultSet.getString("allocation_status"),
                        resultSet.getTimestamp("allocated_at").toInstant(),
                        resultSet.getTimestamp("closed_at") == null
                                ? null
                                : resultSet.getTimestamp("closed_at").toInstant(),
                        resultSet.getString("allocation_source")));
    }

    private void assertColumnAbsent() {
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'computer_entity' AND column_name = 'lab_id'",
                Integer.class));
    }

    private void assertColumnPresent() {
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'computer_entity' AND column_name = 'lab_id'",
                Integer.class));
    }

    private void assertPreservedAllocationSchema() {
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'computer_entity' "
                        + "AND column_name = 'equipment_id'",
                Integer.class));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'computer_entity' "
                        + "AND column_name = 'equipment_id' AND non_unique = 0",
                Integer.class) >= 1);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'equipment_allocation' "
                        + "AND column_name = 'lab_id' AND is_nullable = 'NO'",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.key_column_usage "
                        + "WHERE table_schema = DATABASE() AND table_name = 'equipment_allocation' "
                        + "AND column_name = 'lab_id' AND constraint_name = 'fk_allocation_lab'",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'equipment_allocation' "
                        + "AND index_name = 'idx_allocation_lab_status'",
                Integer.class));
    }

    private void dropTestColumnIfPresent() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'computer_entity' AND column_name = 'lab_id'",
                Integer.class);
        if (count != null && count > 0) {
            jdbcTemplate.execute(
                    "ALTER TABLE `computer_entity` DROP FOREIGN KEY `" + TEST_FK + "`, "
                            + "DROP INDEX `" + TEST_INDEX + "`, DROP COLUMN `lab_id`");
        }
    }

    private void cleanup(Fixture fixture) {
        transactionTemplate.executeWithoutResult(status -> {
            for (Long equipmentId : List.of(
                    fixture.transferredEquipmentId(), fixture.returnedEquipmentId())) {
                jdbcTemplate.update(
                        "DELETE FROM equipment_allocation WHERE equipment_id = ?", equipmentId);
            }
            computerRepository.deleteById(fixture.transferredComputerId());
            computerRepository.deleteById(fixture.returnedComputerId());
            equipmentRepository.deleteById(fixture.transferredEquipmentId());
            equipmentRepository.deleteById(fixture.returnedEquipmentId());
            roomRepository.deleteById(fixture.destinationLabId());
            roomRepository.deleteById(fixture.returnedLabId());
        });
    }

    private record ComputerFixture(Long computerId, Long equipmentId) {
    }

    private record Fixture(
            Long transferredComputerId,
            Long transferredEquipmentId,
            Long returnedComputerId,
            Long returnedEquipmentId,
            Long destinationLabId,
            Long returnedLabId) {
    }

    private record ComputerSnapshot(Long id, Long equipmentId) {
    }

    private record AllocationSnapshot(
            Long id,
            Long equipmentId,
            Long labId,
            String status,
            Instant allocatedAt,
            Instant closedAt,
            String source) {
    }
}
