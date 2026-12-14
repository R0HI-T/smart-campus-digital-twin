package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcampus.smart_campus.entity.ComputerEntity;
import com.smartcampus.smart_campus.entity.ComputerRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class EquipmentAllocationTransactionIntegrationTest {

    @Autowired
    private EquipmentAllocationService allocationService;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private EquipmentAllocationRepository allocationRepository;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private RoomRepository roomRepository;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Test
    void transferFailureRollsBackHistoryAndPreservesComputerProfile() {
        Fixture fixture = createFixture();
        try {
            allocationService.assign(fixture.equipmentId(), fixture.sourceLabId());
            assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(
                    status -> {
                        allocationService.transfer(
                                fixture.equipmentId(), fixture.destinationLabId());
                        throw new IllegalStateException("Simulated failure after transfer.");
                    }));

            List<EquipmentAllocationEntity> history =
                    allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                            fixture.equipmentId());
            assertEquals(1, history.size());
            assertEquals(EquipmentAllocationStatus.ACTIVE, history.get(0).getStatus());
            assertNull(history.get(0).getClosedAt());
            assertTrue(computerRepository.existsById(fixture.computerId()));
            assertEquals(
                    fixture.equipmentId(),
                    computerRepository.findById(fixture.computerId())
                            .orElseThrow()
                            .getEquipment()
                            .getId());
        } finally {
            cleanup(fixture);
        }
    }

    private Fixture createFixture() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity source = newLab(seededLab, "Transfer rollback source");
            LabEntity destination = newLab(seededLab, "Transfer rollback destination");

            EquipmentEntity equipment = new EquipmentEntity();
            equipment.setAssetTag("ROLLBACK-" + UUID.randomUUID());
            equipment.setCategory(EquipmentCategory.COMPUTER);
            equipment.setEquipmentName("Transfer rollback test equipment");
            equipment.setStatus(EquipmentStatus.OPERATIONAL);
            equipmentRepository.saveAndFlush(equipment);

            ComputerEntity computer = new ComputerEntity();
            computer.setComputerNO(99702);
            computer.setProcessor("Rollback test processor");
            computer.setRam(8);
            computer.setStorage(256);
            computer.setEquipment(equipment);
            computerRepository.saveAndFlush(computer);
            return new Fixture(
                    equipment.getId(), source.getId(), destination.getId(), computer.getId());
        });
    }

    private LabEntity newLab(LabEntity seededLab, String name) {
        LabEntity lab = new LabEntity();
        lab.setRoomNo(910_000 + (int) (Math.random() * 80_000));
        lab.setLabName(name);
        lab.setCapacityOfStudents(10);
        lab.setFloor(seededLab.getFloor());
        return roomRepository.saveAndFlush(lab);
    }

    private void cleanup(Fixture fixture) {
        transactionTemplate.executeWithoutResult(status -> {
            allocationRepository.deleteAll(
                    allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                            fixture.equipmentId()));
            allocationRepository.flush();
            computerRepository.deleteById(fixture.computerId());
            computerRepository.flush();
            equipmentRepository.deleteById(fixture.equipmentId());
            equipmentRepository.flush();
            roomRepository.deleteById(fixture.destinationLabId());
            roomRepository.deleteById(fixture.sourceLabId());
            roomRepository.flush();
        });
    }

    private record Fixture(
            Long equipmentId,
            Long sourceLabId,
            Long destinationLabId,
            Long computerId) {
    }
}
