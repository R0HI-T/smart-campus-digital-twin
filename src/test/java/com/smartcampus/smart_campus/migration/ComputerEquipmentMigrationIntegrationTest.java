package com.smartcampus.smart_campus.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcampus.smart_campus.CampusDataInitializer;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerRepository;
import com.smartcampus.smart_campus.entity.DataSizeUnit;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class ComputerEquipmentMigrationIntegrationTest {

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private ComputerEquipmentMigrationRunner migrationRunner;

    @Autowired
    private ComputerAllocationBackfillRunner allocationBackfillRunner;

    @Autowired
    private LegacyComputerLabRelationshipMigrationRunner legacyLabMigrationRunner;

    @Autowired
    private ApplicationMigrationMarkerRepository migrationMarkerRepository;

    @Autowired
    private ComputerEquipmentMigrationService migrationService;

    @Autowired
    private CampusDataInitializer campusDataInitializer;

    @Autowired
    private List<ApplicationRunner> applicationRunners;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Test
    void migrationRunnerIsOrderedAfterCampusInitializer() {
        int initializerIndex = applicationRunners.indexOf(campusDataInitializer);
        int migrationIndex = applicationRunners.indexOf(migrationRunner);

        assertTrue(initializerIndex >= 0);
        assertTrue(migrationIndex > initializerIndex);
    }

    @Test
    @Transactional
    void freshCampusInitializationIsFollowedByEquipmentMigration() throws Exception {
        entityManager.clear();
        jdbcTemplate.update("DELETE FROM equipment_allocation");
        jdbcTemplate.update("DELETE FROM computer_entity");
        jdbcTemplate.update("DELETE FROM equipment_entity");
        jdbcTemplate.update("DELETE FROM room_entity");
        jdbcTemplate.update("DELETE FROM floor_entity");
        jdbcTemplate.update("DELETE FROM building_entity");
        jdbcTemplate.update("DELETE FROM campus_entity");
        migrationMarkerRepository.deleteById(
                ComputerAllocationBackfillService.MIGRATION_KEY);
        entityManager.clear();

        ApplicationArguments args = new DefaultApplicationArguments(new String[0]);
        campusDataInitializer.run(args);
        migrationRunner.run(args);
        allocationBackfillRunner.run(args);
        legacyLabMigrationRunner.run(args);
        entityManager.flush();
        entityManager.clear();

        LabEntity lab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
        List<ComputerEntity> computers = computerRepository.findAllCurrentlyAllocatedToLab(
                        lab.getId(), EquipmentAllocationStatus.ACTIVE).stream()
                .sorted(Comparator.comparingInt(ComputerEntity::getComputerNO))
                .toList();
        assertEquals(4, computers.size());
        assertEquals(4, equipmentRepository.count());
        assertTrue(migrationMarkerRepository.existsById(
                ComputerAllocationBackfillService.MIGRATION_KEY));
        assertTrue(migrationMarkerRepository.existsById(
                LegacyComputerLabRelationshipMigrationService.MIGRATION_KEY));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'computer_entity' "
                        + "AND column_name = 'lab_id'",
                Integer.class));
        assertSeededComputersMigrated(computers);
    }

    @Test
    void migratesComputersOnAnAlreadyPopulatedDatabase() throws Exception {
        Long computerId = createComputer(99001);
        try {
            migrationRunner.run(applicationArguments());

            ComputerEntity migrated = findComputer(computerId);
            assertNotNull(migrated.getEquipment());
            assertEquals("CMP-" + computerId, migrated.getEquipment().getAssetTag());
            assertEquals(EquipmentCategory.COMPUTER, migrated.getEquipment().getCategory());
            assertEquals(EquipmentStatus.UNKNOWN, migrated.getEquipment().getStatus());
            assertNull(migrated.getEquipment().getManufacturer());
            assertNull(migrated.getEquipment().getModel());
            assertNull(migrated.getEquipment().getSerialNumber());
            assertNull(migrated.getEquipment().getPurchaseDate());
            assertNull(migrated.getEquipment().getPurchaseCost());
            assertNull(migrated.getEquipment().getCurrency());
        } finally {
            deleteComputerAndEquipment(computerId, null);
        }
    }

    @Test
    void repeatedExecutionDoesNotCreateOrChangeEquipment() throws Exception {
        Long computerId = createComputer(99002);
        try {
            migrationRunner.run(applicationArguments());
            ComputerSnapshot afterFirstRun = snapshot(computerId);
            long equipmentCount = equipmentRepository.count();

            migrationRunner.run(applicationArguments());
            ComputerSnapshot afterSecondRun = snapshot(computerId);

            assertEquals(equipmentCount, equipmentRepository.count());
            assertEquals(afterFirstRun, afterSecondRun);
        } finally {
            deleteComputerAndEquipment(computerId, null);
        }
    }

    @Test
    void conflictingAssetTagFailsWithoutChangingTheComputer() throws Exception {
        Long computerId = createComputer(99003);
        EquipmentEntity conflictingEquipment = createEquipment(
                "CMP-" + computerId, EquipmentCategory.OTHER);
        try {
            assertThrows(
                    IllegalStateException.class,
                    () -> migrationRunner.run(applicationArguments()));

            assertNull(findComputer(computerId).getEquipment());
            assertEquals(
                    EquipmentCategory.OTHER,
                    findEquipment(conflictingEquipment.getId()).getCategory());
        } finally {
            deleteComputerAndEquipment(computerId, conflictingEquipment.getId());
        }
    }

    @Test
    void invalidExistingEquipmentAssociationFailsVisibly() throws Exception {
        Long computerId = createComputer(99004);
        EquipmentEntity invalidEquipment = createEquipment(
                "INVALID-" + computerId, EquipmentCategory.OTHER);
        try {
            associateComputer(computerId, invalidEquipment);

            assertThrows(
                    IllegalStateException.class,
                    () -> migrationRunner.run(applicationArguments()));

            assertEquals(
                    invalidEquipment.getId(),
                    findComputer(computerId).getEquipment().getId());
        } finally {
            deleteComputerAndEquipment(computerId, invalidEquipment.getId());
        }
    }

    @Test
    void partialMigrationFailureRollsBackEarlierEquipmentAndLinks() throws Exception {
        Long firstComputerId = createComputer(99005);
        Long secondComputerId = createComputer(99006);
        EquipmentEntity conflict = createEquipment(
                "CMP-" + secondComputerId, EquipmentCategory.OTHER);
        try {
            assertTrue(firstComputerId < secondComputerId);
            assertThrows(
                    IllegalStateException.class,
                    () -> migrationService.migrate());

            assertNull(findComputer(firstComputerId).getEquipment());
            assertNull(findComputer(secondComputerId).getEquipment());
            assertFalse(equipmentRepository.existsByAssetTag("CMP-" + firstComputerId));
            assertTrue(equipmentRepository.existsById(conflict.getId()));
        } finally {
            deleteComputerAndEquipment(firstComputerId, null);
            deleteComputerAndEquipment(secondComputerId, conflict.getId());
        }
    }

    @Test
    void migrationPreservesComputerIdentitySpecificationsAndEquipmentAssociations()
            throws Exception {
        List<ComputerSnapshot> before = allComputerSnapshots();

        migrationRunner.run(applicationArguments());

        assertEquals(before, allComputerSnapshots());
        transactionTemplate.executeWithoutResult(status ->
                assertSeededComputersMigrated(seedComputerSnapshotsInTransaction()));
    }

    private void assertSeededComputersMigrated(List<ComputerEntity> computers) {
        List<ComputerEntity> sorted = computers.stream()
                .sorted(Comparator.comparingInt(ComputerEntity::getComputerNO))
                .toList();
        assertEquals(List.of(1, 2, 3, 4), sorted.stream()
                .map(ComputerEntity::getComputerNO)
                .toList());
        for (ComputerEntity computer : sorted) {
            assertEquals(16, computer.getRam());
            assertEquals(512, computer.getStorage());
            assertEquals("i5 intel", computer.getProcessor());
            assertEquals(DataSizeUnit.GB, computer.getRamUnit());
            assertEquals(DataSizeUnit.GB, computer.getStorageUnit());
            assertNotNull(computer.getEquipment());
            assertEquals("CMP-" + computer.getId(), computer.getEquipment().getAssetTag());
            assertEquals(EquipmentCategory.COMPUTER, computer.getEquipment().getCategory());
            assertEquals(EquipmentStatus.UNKNOWN, computer.getEquipment().getStatus());
        }
    }

    private Long createComputer(int computerNumber) {
        return transactionTemplate.execute(status -> {
            ComputerEntity computer = new ComputerEntity();
            computer.setComputerNO(computerNumber);
            computer.setRam(32);
            computer.setStorage(1024);
            computer.setProcessor("Test processor");
            return computerRepository.saveAndFlush(computer).getId();
        });
    }

    private EquipmentEntity createEquipment(String assetTag, EquipmentCategory category) {
        return transactionTemplate.execute(status -> {
            EquipmentEntity equipment = new EquipmentEntity();
            equipment.setAssetTag(assetTag);
            equipment.setCategory(category);
            equipment.setEquipmentName("Migration test equipment");
            equipment.setStatus(EquipmentStatus.UNKNOWN);
            return equipmentRepository.saveAndFlush(equipment);
        });
    }

    private void associateComputer(Long computerId, EquipmentEntity equipment) {
        transactionTemplate.executeWithoutResult(status -> {
            ComputerEntity computer = computerRepository.findById(computerId).orElseThrow();
            computer.setEquipment(equipmentRepository.findById(equipment.getId()).orElseThrow());
            computerRepository.saveAndFlush(computer);
        });
    }

    private ComputerEntity findComputer(Long id) {
        return transactionTemplate.execute(status -> {
            ComputerEntity computer = computerRepository.findById(id).orElseThrow();
            if (computer.getEquipment() != null) {
                computer.getEquipment().getCategory();
            }
            return computer;
        });
    }

    private EquipmentEntity findEquipment(Long id) {
        return transactionTemplate.execute(status ->
                equipmentRepository.findById(id).orElseThrow());
    }

    private ComputerSnapshot snapshot(Long id) {
        return transactionTemplate.execute(status -> {
            ComputerEntity computer = computerRepository.findById(id).orElseThrow();
            return snapshot(computer);
        });
    }

    private List<ComputerSnapshot> allComputerSnapshots() {
        return transactionTemplate.execute(status ->
                computerRepository.findAllForEquipmentMigration().stream()
                        .map(ComputerEquipmentMigrationIntegrationTest::snapshot)
                        .toList());
    }

    private void deleteComputerAndEquipment(Long computerId, Long extraEquipmentId) {
        transactionTemplate.executeWithoutResult(status -> {
            ComputerEntity computer = computerRepository.findById(computerId).orElse(null);
            Long linkedEquipmentId = computer == null || computer.getEquipment() == null
                    ? null
                    : computer.getEquipment().getId();
            if (computer != null) {
                computerRepository.delete(computer);
            }
            if (linkedEquipmentId != null) {
                equipmentRepository.deleteById(linkedEquipmentId);
            }
            if (extraEquipmentId != null
                    && !Objects.equals(extraEquipmentId, linkedEquipmentId)) {
                equipmentRepository.deleteById(extraEquipmentId);
            }
        });
    }

    private static ComputerSnapshot snapshot(ComputerEntity computer) {
        EquipmentEntity equipment = computer.getEquipment();
        return new ComputerSnapshot(
                computer.getId(),
                computer.getComputerNO(),
                computer.getRam(),
                computer.getStorage(),
                computer.getProcessor(),
                computer.getRamUnit(),
                computer.getStorageUnit(),
                equipment == null ? null : equipment.getId(),
                equipment == null ? null : equipment.getAssetTag(),
                equipment == null ? null : equipment.getCategory(),
                equipment == null ? null : equipment.getEquipmentName(),
                equipment == null ? null : equipment.getManufacturer(),
                equipment == null ? null : equipment.getModel(),
                equipment == null ? null : equipment.getSerialNumber(),
                equipment == null ? null : equipment.getPurchaseDate(),
                equipment == null ? null : equipment.getPurchaseCost(),
                equipment == null ? null : equipment.getCurrency(),
                equipment == null ? null : equipment.getStatus(),
                equipment == null ? null : equipment.getCreatedAt(),
                equipment == null ? null : equipment.getUpdatedAt());
    }

    private List<ComputerEntity> seedComputerSnapshotsInTransaction() {
        LabEntity lab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
        return computerRepository.findAllCurrentlyAllocatedToLab(
                        lab.getId(), EquipmentAllocationStatus.ACTIVE).stream()
                .filter(computer -> computer.getComputerNO() >= 1
                        && computer.getComputerNO() <= 4)
                .toList();
    }

    private ApplicationArguments applicationArguments() {
        return new DefaultApplicationArguments(new String[0]);
    }

    private record ComputerSnapshot(
            Long id,
            int computerNumber,
            int ram,
            int storage,
            String processor,
            DataSizeUnit ramUnit,
            DataSizeUnit storageUnit,
            Long equipmentId,
            String assetTag,
            EquipmentCategory category,
            String equipmentName,
            String manufacturer,
            String model,
            String serialNumber,
            LocalDate purchaseDate,
            BigDecimal purchaseCost,
            String currency,
            EquipmentStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }
}
