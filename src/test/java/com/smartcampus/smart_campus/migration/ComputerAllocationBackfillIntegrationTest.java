package com.smartcampus.smart_campus.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcampus.smart_campus.CampusDataInitializer;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerEntity;
import com.smartcampus.smart_campus.entity.ApplicationMigrationMarkerRepository;
import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.DataSizeUnit;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationSource;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class ComputerAllocationBackfillIntegrationTest {

    @Autowired
    private ComputerAllocationBackfillService backfillService;

    @Autowired
    private ComputerAllocationBackfillRunner backfillRunner;

    @Autowired
    private ComputerEquipmentMigrationRunner equipmentMigrationRunner;

    @Autowired
    private CampusDataInitializer campusDataInitializer;

    @Autowired
    private List<ApplicationRunner> applicationRunners;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private EquipmentAllocationRepository allocationRepository;

    @Autowired
    private ApplicationMigrationMarkerRepository markerRepository;

    @Autowired
    private RoomRepository roomRepository;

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
    void runnerIsOrderedAfterCampusInitializationAndEquipmentMigration() {
        int initializerIndex = applicationRunners.indexOf(campusDataInitializer);
        int equipmentMigrationIndex = applicationRunners.indexOf(equipmentMigrationRunner);
        int backfillIndex = applicationRunners.indexOf(backfillRunner);

        assertTrue(initializerIndex >= 0);
        assertTrue(equipmentMigrationIndex > initializerIndex);
        assertTrue(backfillIndex > equipmentMigrationIndex);
    }

    @Test
    @Transactional
    void fourSeededComputersHaveBackfilledAllocationsAtTheDsaLab() {
        LabEntity lab = seededLab();
        List<ComputerEntity> computers = computerRepository.findAllCurrentlyAllocatedToLab(
                        lab.getId(), EquipmentAllocationStatus.ACTIVE).stream()
                .sorted(Comparator.comparingInt(ComputerEntity::getComputerNO))
                .toList();

        assertEquals(4, computers.size());
        assertEquals(List.of(1, 2, 3, 4), computers.stream()
                .map(ComputerEntity::getComputerNO)
                .toList());
        for (ComputerEntity computer : computers) {
            EquipmentEntity equipment = computer.getEquipment();
            EquipmentAllocationEntity allocation = allocationRepository
                    .findByEquipment_IdAndStatus(
                            equipment.getId(), EquipmentAllocationStatus.ACTIVE)
                    .orElseThrow();

            assertEquals(16, computer.getRam());
            assertEquals(512, computer.getStorage());
            assertEquals(DataSizeUnit.GB, computer.getRamUnit());
            assertEquals(DataSizeUnit.GB, computer.getStorageUnit());
            assertEquals("i5 intel", computer.getProcessor());
            assertEquals(EquipmentCategory.COMPUTER, equipment.getCategory());
            assertEquals(EquipmentStatus.UNKNOWN, equipment.getStatus());
            assertEquals(equipment.getId(), allocation.getEquipment().getId());
            assertEquals(lab.getId(), allocation.getLab().getId());
            assertEquals(EquipmentAllocationStatus.ACTIVE, allocation.getStatus());
            assertEquals(EquipmentAllocationSource.LEGACY_BACKFILL, allocation.getSource());
            assertNotNull(allocation.getAllocatedAt());
            assertNull(allocation.getClosedAt());
        }
        assertEquals(4, allocationRepository.findAllByLab_IdAndStatusOrderByAllocatedAtDescIdDesc(
                lab.getId(), EquipmentAllocationStatus.ACTIVE).size());
        assertTrue(markerRepository.existsById(ComputerAllocationBackfillService.MIGRATION_KEY));
    }

    @Test
    @Transactional
    void repeatedExecutionSkipsWithoutChangingAllocationsMarkerOrComputerData() {
        List<ComputerSnapshot> before = computerSnapshots();
        List<AllocationSnapshot> allocationsBefore = allocationSnapshots();
        Instant markerAppliedAt = markerRepository
                .findById(ComputerAllocationBackfillService.MIGRATION_KEY)
                .orElseThrow()
                .getAppliedAt();

        ComputerAllocationBackfillService.MigrationResult result = backfillService.backfill();

        assertTrue(result.alreadyApplied());
        assertEquals(0, result.allocationsCreated());
        assertEquals(before, computerSnapshots());
        assertEquals(allocationsBefore, allocationSnapshots());
        assertEquals(
                markerAppliedAt,
                markerRepository.findById(ComputerAllocationBackfillService.MIGRATION_KEY)
                        .orElseThrow()
                        .getAppliedAt());
    }

    @Test
    @Transactional
    void migrationScanPreservesExistingComputerAndAllocationSnapshots() {
        List<ComputerSnapshot> computersBefore = computerSnapshots();
        List<AllocationSnapshot> allocationsBefore = allocationSnapshots();
        removeMigrationMarkerForTransaction();

        ComputerAllocationBackfillService.MigrationResult result = backfillService.backfill();

        assertEquals(4, result.computersScanned());
        assertEquals(0, result.allocationsCreated());
        assertEquals(4, result.existingAllocationsMatched());
        assertEquals(computersBefore, computerSnapshots());
        assertEquals(allocationsBefore, allocationSnapshots());
    }

    @Test
    @Transactional
    void rejectsEquipmentWithAnInvalidCategory() {
        removeMigrationMarkerForTransaction();
        EquipmentEntity invalidEquipment = equipmentRepository.saveAndFlush(
                newEquipment(EquipmentCategory.OTHER));
        ComputerEntity computer = computerRepository.saveAndFlush(
                newComputer(99101, seededLab(), invalidEquipment));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> backfillService.backfill());

        assertTrue(exception.getMessage().contains("not category COMPUTER"));
        assertNotNull(computer.getId());
    }

    @Test
    @Transactional
    void rejectsComputerWithoutEquipmentAssociation() {
        removeMigrationMarkerForTransaction();
        ComputerEntity computer = computerRepository.saveAndFlush(
                newComputer(99102, seededLab(), null));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> backfillService.backfill());

        assertTrue(exception.getMessage().contains("has no equipment association"));
        assertNotNull(computer.getId());
    }

    @Test
    @Transactional
    void rejectsComputerWithoutAllocationHistory() {
        removeMigrationMarkerForTransaction();
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(
                newEquipment(EquipmentCategory.COMPUTER));
        ComputerEntity computer = computerRepository.saveAndFlush(
                newComputer(99103, null, equipment));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> backfillService.backfill());

        assertTrue(exception.getMessage().contains("has no allocation history"));
        assertFalse(markerRepository.existsById(ComputerAllocationBackfillService.MIGRATION_KEY));
        assertTrue(allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                equipment.getId()).isEmpty());
        assertNotNull(computer.getId());
    }

    @Test
    @Transactional
    void preservesExistingAllocationWhenLegacyProjectionDisagrees() {
        removeMigrationMarkerForTransaction();
        LabEntity legacyLab = seededLab();
        LabEntity allocatedLab = newLab("Allocation authority test lab");
        EquipmentEntity equipment = equipmentRepository.saveAndFlush(
                newEquipment(EquipmentCategory.COMPUTER));
        ComputerEntity computer = computerRepository.saveAndFlush(
                newComputer(99105, legacyLab, equipment));
        allocationRepository.saveAndFlush(newAllocation(
                equipment, allocatedLab, EquipmentAllocationStatus.ACTIVE,
                EquipmentAllocationSource.API));

        List<AllocationSnapshot> before = allocationSnapshots();
        Long legacyLabIdBefore = legacyLabId(computer.getId());
        ComputerAllocationBackfillService.MigrationResult result = backfillService.backfill();

        assertEquals(5, result.computersScanned());
        assertEquals(before, allocationSnapshots());
        assertEquals(legacyLabIdBefore, legacyLabId(computer.getId()));
        assertEquals(allocatedLab.getId(), allocationRepository
                .findByEquipment_IdAndStatus(equipment.getId(), EquipmentAllocationStatus.ACTIVE)
                .orElseThrow()
                .getLab()
                .getId());
        assertTrue(markerRepository.existsById(ComputerAllocationBackfillService.MIGRATION_KEY));
    }

    @Test
    void simulatedFailureRollsBackMarkerWithoutChangingAllocationHistory() {
        Instant originalMarkerTime = transactionTemplate.execute(status -> {
            ApplicationMigrationMarkerEntity marker = markerRepository
                    .findById(ComputerAllocationBackfillService.MIGRATION_KEY)
                    .orElseThrow();
            Instant appliedAt = marker.getAppliedAt();
            markerRepository.delete(marker);
            markerRepository.flush();
            return appliedAt;
        });
        RollbackFixture fixture = createRollbackFixture();
        List<AllocationSnapshot> allocationsBefore = transactionTemplate.execute(status ->
                allocationSnapshots());

        try {
            assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(
                    status -> {
                        backfillService.backfill();
                        throw new IllegalStateException("Simulated failure after marker save.");
                    }));

            assertEquals(allocationsBefore, transactionTemplate.execute(status ->
                    allocationSnapshots()));
            assertFalse(markerRepository.existsById(
                    ComputerAllocationBackfillService.MIGRATION_KEY));
        } finally {
            cleanupRollbackFixture(fixture, originalMarkerTime);
        }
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

    private void removeMigrationMarkerForTransaction() {
        markerRepository.deleteById(ComputerAllocationBackfillService.MIGRATION_KEY);
        markerRepository.flush();
    }

    private List<ComputerSnapshot> computerSnapshots() {
        return computerRepository.findAllForEquipmentMigration().stream()
                .map(computer -> new ComputerSnapshot(
                        computer.getId(),
                        computer.getComputerNO(),
                        computer.getRam(),
                        computer.getStorage(),
                        computer.getProcessor(),
                        computer.getRamUnit(),
                        computer.getStorageUnit(),
                        legacyLabId(computer.getId()),
                        computer.getEquipment().getId()))
                .toList();
    }

    private List<AllocationSnapshot> allocationSnapshots() {
        return allocationRepository.findAll().stream()
                .sorted(Comparator.comparing(EquipmentAllocationEntity::getId))
                .map(allocation -> new AllocationSnapshot(
                        allocation.getId(),
                        allocation.getEquipment().getId(),
                        allocation.getLab().getId(),
                        allocation.getStatus(),
                        allocation.getAllocatedAt(),
                        allocation.getClosedAt(),
                        allocation.getSource()))
                .toList();
    }

    private EquipmentEntity newEquipment(EquipmentCategory category) {
        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag("BACKFILL-" + UUID.randomUUID());
        equipment.setCategory(category);
        equipment.setEquipmentName("Backfill integration test equipment");
        equipment.setStatus(EquipmentStatus.UNKNOWN);
        return equipment;
    }

    private static ComputerEntity newComputer(
            int computerNumber,
            LabEntity lab,
            EquipmentEntity equipment) {
        ComputerEntity computer = new ComputerEntity();
        computer.setComputerNO(computerNumber);
        computer.setRam(8);
        computer.setStorage(256);
        computer.setProcessor("Test processor");
        if (equipment != null) {
            computer.setEquipment(equipment);
        }
        computer.setLab(lab);
        return computer;
    }

    private Long legacyLabId(Long computerId) {
        return jdbcTemplate.queryForObject(
                "SELECT lab_id FROM computer_entity WHERE id = ?",
                Long.class,
                computerId);
    }

    private EquipmentAllocationEntity newAllocation(
            EquipmentEntity equipment,
            LabEntity lab,
            EquipmentAllocationStatus status,
            EquipmentAllocationSource source) {
        EquipmentAllocationEntity allocation = new EquipmentAllocationEntity();
        allocation.setEquipment(equipment);
        allocation.setLab(lab);
        allocation.setStatus(status);
        allocation.setSource(source);
        allocation.setAllocatedAt(Instant.now());
        return allocation;
    }

    private RollbackFixture createRollbackFixture() {
        return transactionTemplate.execute(status -> {
            LabEntity legacyLab = seededLab();
            LabEntity destinationLab = newLab("Rollback conflict destination");
            EquipmentEntity firstEquipment = equipmentRepository.saveAndFlush(
                    newEquipment(EquipmentCategory.COMPUTER));
            EquipmentEntity secondEquipment = equipmentRepository.saveAndFlush(
                    newEquipment(EquipmentCategory.COMPUTER));
            ComputerEntity firstComputer = computerRepository.saveAndFlush(
                    newComputer(99201, legacyLab, firstEquipment));
            ComputerEntity secondComputer = computerRepository.saveAndFlush(
                    newComputer(99202, legacyLab, secondEquipment));
            allocationRepository.saveAndFlush(newAllocation(
                    firstEquipment,
                    legacyLab,
                    EquipmentAllocationStatus.ACTIVE,
                    EquipmentAllocationSource.LEGACY_BACKFILL));
            allocationRepository.saveAndFlush(newAllocation(
                    secondEquipment,
                    destinationLab,
                    EquipmentAllocationStatus.ACTIVE,
                    EquipmentAllocationSource.API));
            return new RollbackFixture(
                    firstComputer.getId(),
                    firstEquipment.getId(),
                    secondComputer.getId(),
                    secondEquipment.getId(),
                    destinationLab.getId());
        });
    }

    private void cleanupRollbackFixture(RollbackFixture fixture, Instant originalMarkerTime) {
        transactionTemplate.executeWithoutResult(status -> {
            for (Long equipmentId : List.of(
                    fixture.firstEquipmentId(), fixture.secondEquipmentId())) {
                allocationRepository.deleteAll(
                        allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                                equipmentId));
            }
            allocationRepository.flush();

            computerRepository.deleteById(fixture.firstComputerId());
            computerRepository.deleteById(fixture.secondComputerId());
            computerRepository.flush();

            equipmentRepository.deleteById(fixture.firstEquipmentId());
            equipmentRepository.deleteById(fixture.secondEquipmentId());
            equipmentRepository.flush();

            roomRepository.deleteById(fixture.destinationLabId());
            roomRepository.flush();

            markerRepository.deleteById(ComputerAllocationBackfillService.MIGRATION_KEY);
            markerRepository.saveAndFlush(new ApplicationMigrationMarkerEntity(
                    ComputerAllocationBackfillService.MIGRATION_KEY,
                    originalMarkerTime));
        });
    }

    private static int uniqueRoomNumber() {
        return 700_000 + (int) (Math.random() * 100_000);
    }

    private record ComputerSnapshot(
            Long id,
            int number,
            int ram,
            int storage,
            String processor,
            com.smartcampus.smart_campus.entity.DataSizeUnit ramUnit,
            com.smartcampus.smart_campus.entity.DataSizeUnit storageUnit,
            Long labId,
            Long equipmentId) {
    }

    private record AllocationSnapshot(
            Long id,
            Long equipmentId,
            Long labId,
            EquipmentAllocationStatus status,
            Instant allocatedAt,
            Instant closedAt,
            EquipmentAllocationSource source) {
    }

    private record RollbackFixture(
            Long firstComputerId,
            Long firstEquipmentId,
            Long secondComputerId,
            Long secondEquipmentId,
            Long destinationLabId) {
    }
}
