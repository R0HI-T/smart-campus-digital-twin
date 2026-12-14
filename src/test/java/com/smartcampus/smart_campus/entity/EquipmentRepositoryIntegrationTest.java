package com.smartcampus.smart_campus.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcampus.smart_campus.EquipmentAllocationService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class EquipmentRepositoryIntegrationTest {

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private EquipmentAllocationService allocationService;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Validator validator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void persistsEquipmentFieldsAndLifecycleTimestamps() {
        EquipmentEntity equipment = validEquipment(uniqueAssetTag());
        equipment.setManufacturer("Test manufacturer");
        equipment.setModel("Test model");
        equipment.setSerialNumber("SERIAL-" + UUID.randomUUID());
        equipment.setPurchaseCost(new BigDecimal("125.50"));
        equipment.setCurrency("INR");

        EquipmentEntity saved = equipmentRepository.saveAndFlush(equipment);
        Long equipmentId = saved.getId();

        assertNotNull(equipmentId);
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
        assertTrue(!saved.getUpdatedAt().isBefore(saved.getCreatedAt()));

        entityManager.clear();
        EquipmentEntity retrieved = equipmentRepository.findById(equipmentId).orElseThrow();
        assertEquals(equipment.getAssetTag(), retrieved.getAssetTag());
        assertEquals(EquipmentCategory.COMPUTER, retrieved.getCategory());
        assertEquals("Computer inventory test", retrieved.getEquipmentName());
        assertEquals(new BigDecimal("125.50"), retrieved.getPurchaseCost());
        assertEquals("INR", retrieved.getCurrency());
        assertNotNull(retrieved.getCreatedAt());
        assertNotNull(retrieved.getUpdatedAt());
        assertTrue(equipmentRepository.existsByAssetTag(retrieved.getAssetTag()));
        assertEquals(equipmentId, equipmentRepository.findByAssetTag(retrieved.getAssetTag())
                .orElseThrow().getId());
    }

    @Test
    void databaseEnforcesGloballyUniqueAssetTags() {
        String assetTag = uniqueAssetTag();
        equipmentRepository.saveAndFlush(validEquipment(assetTag));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> equipmentRepository.saveAndFlush(validEquipment(assetTag)));
    }

    @Test
    void optionalEquipmentLinkAndAllocationUseProfilesWithoutLegacyLabWrites() {
        LabEntity lab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
        List<ComputerSnapshot> existingBefore = computerRepository.findAllCurrentlyAllocatedToLab(
                        lab.getId(), EquipmentAllocationStatus.ACTIVE).stream()
                .map(EquipmentRepositoryIntegrationTest::snapshot)
                .sorted(Comparator.comparingInt(ComputerSnapshot::computerNumber))
                .toList();

        assertEquals(4, existingBefore.size());
        assertEquals(List.of(1, 2, 3, 4), existingBefore.stream()
                .map(ComputerSnapshot::computerNumber)
                .toList());
        for (ComputerEntity computer : computerRepository.findAllCurrentlyAllocatedToLab(
                lab.getId(), EquipmentAllocationStatus.ACTIVE)) {
            assertEquals(16, computer.getRam());
            assertEquals(512, computer.getStorage());
            assertEquals("i5 intel", computer.getProcessor());
            assertNotNull(computer.getEquipment());
            assertEquals(EquipmentCategory.COMPUTER, computer.getEquipment().getCategory());
            assertEquals(EquipmentStatus.UNKNOWN, computer.getEquipment().getStatus());
            assertEquals(DataSizeUnit.GB, computer.getRamUnit());
            assertEquals(DataSizeUnit.GB, computer.getStorageUnit());
        }

        EquipmentEntity equipment = equipmentRepository.saveAndFlush(
                validEquipment(uniqueAssetTag()));
        equipment.setStatus(EquipmentStatus.OPERATIONAL);
        equipmentRepository.saveAndFlush(equipment);
        ComputerEntity additionalComputer = new ComputerEntity();
        additionalComputer.setComputerNO(9001);
        additionalComputer.setProcessor("Test processor");
        additionalComputer.setRam(32);
        additionalComputer.setRamUnit(DataSizeUnit.GB);
        additionalComputer.setStorage(1024);
        additionalComputer.setStorageUnit(DataSizeUnit.GB);
        additionalComputer.setEquipment(equipment);
        computerRepository.saveAndFlush(additionalComputer);
        allocationService.assign(equipment.getId(), lab.getId());

        Long computerId = additionalComputer.getId();
        Long labId = lab.getId();
        Long equipmentId = equipment.getId();
        entityManager.clear();

        ComputerEntity retrievedComputer = entityManager.find(ComputerEntity.class, computerId);
        assertNotNull(retrievedComputer);
        assertEquals(equipmentId, retrievedComputer.getEquipment().getId());
        assertNull(jdbcTemplate.queryForObject(
                "SELECT lab_id FROM computer_entity WHERE id = ?",
                Long.class,
                computerId));
        assertEquals(DataSizeUnit.GB, retrievedComputer.getRamUnit());
        assertEquals(DataSizeUnit.GB, retrievedComputer.getStorageUnit());

        List<ComputerEntity> currentlyAllocated = computerRepository.findAllCurrentlyAllocatedToLab(
                labId, EquipmentAllocationStatus.ACTIVE);
        assertEquals(5, currentlyAllocated.size());
        List<ComputerSnapshot> existingAfter = currentlyAllocated.stream()
                .filter(computer -> existingBefore.stream()
                        .anyMatch(before -> before.id().equals(computer.getId())))
                .map(EquipmentRepositoryIntegrationTest::snapshot)
                .sorted(Comparator.comparingInt(ComputerSnapshot::computerNumber))
                .toList();
        assertEquals(existingBefore, existingAfter);
    }

    @Test
    void validatesRequiredInventoryFieldsAndNonnegativeCost() {
        EquipmentEntity equipment = validEquipment(uniqueAssetTag());
        equipment.setAssetTag(" ");
        equipment.setEquipmentName("");
        equipment.setCategory(null);
        equipment.setStatus(null);
        equipment.setPurchaseCost(new BigDecimal("-0.01"));
        equipment.setCurrency("usd");

        Set<String> invalidFields = validator.validate(equipment).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());

        assertTrue(invalidFields.containsAll(Set.of(
                "assetTag",
                "equipmentName",
                "category",
                "status",
                "purchaseCost",
                "currency")));
    }

    private static EquipmentEntity validEquipment(String assetTag) {
        EquipmentEntity equipment = new EquipmentEntity();
        equipment.setAssetTag(assetTag);
        equipment.setCategory(EquipmentCategory.COMPUTER);
        equipment.setEquipmentName("Computer inventory test");
        equipment.setStatus(EquipmentStatus.UNKNOWN);
        return equipment;
    }

    private static ComputerSnapshot snapshot(ComputerEntity computer) {
        return new ComputerSnapshot(
                computer.getId(),
                computer.getComputerNO(),
                computer.getRam(),
                computer.getStorage(),
                computer.getProcessor());
    }

    private static String uniqueAssetTag() {
        return "TEST-" + UUID.randomUUID();
    }

    private record ComputerSnapshot(
            Long id,
            int computerNumber,
            int ram,
            int storage,
            String processor) {
    }
}
