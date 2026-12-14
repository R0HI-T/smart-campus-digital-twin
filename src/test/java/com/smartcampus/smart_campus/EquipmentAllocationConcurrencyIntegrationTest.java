package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcampus.smart_campus.entity.EquipmentAllocationEntity;
import com.smartcampus.smart_campus.entity.EquipmentAllocationRepository;
import com.smartcampus.smart_campus.entity.EquipmentAllocationStatus;
import com.smartcampus.smart_campus.entity.EquipmentCategory;
import com.smartcampus.smart_campus.entity.EquipmentEntity;
import com.smartcampus.smart_campus.entity.EquipmentRepository;
import com.smartcampus.smart_campus.entity.EquipmentStatus;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.exception.EquipmentAllocationException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class EquipmentAllocationConcurrencyIntegrationTest {

    @Autowired
    private EquipmentAllocationService allocationService;

    @Autowired
    private EquipmentRepository equipmentRepository;

    @Autowired
    private EquipmentAllocationRepository allocationRepository;

    @Autowired
    private RoomRepository roomRepository;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Test
    void concurrentAssignmentsCreateOnlyOneActiveAllocation() throws Exception {
        Fixture fixture = createFixture();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> tryAssign(fixture, ready, start));
            Future<Boolean> second = executor.submit(() -> tryAssign(fixture, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<Boolean> results = List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS));

            assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
            assertTrue(allocationRepository.existsByEquipment_IdAndStatus(
                    fixture.equipmentId(), EquipmentAllocationStatus.ACTIVE));
            assertEquals(1, allocationRepository
                    .findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(fixture.equipmentId())
                    .stream()
                    .filter(allocation -> allocation.getStatus()
                            == EquipmentAllocationStatus.ACTIVE)
                    .count());
        } finally {
            start.countDown();
            executor.shutdownNow();
            cleanup(fixture);
        }
    }

    private boolean tryAssign(Fixture fixture, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent assignment.");
        }
        try {
            allocationService.assign(fixture.equipmentId(), fixture.labId());
            return true;
        } catch (EquipmentAllocationException exception) {
            if (exception.getCode()
                    == EquipmentAllocationException.Code.ALLOCATION_CONFLICT) {
                return false;
            }
            throw exception;
        }
    }

    private Fixture createFixture() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity lab = new LabEntity();
            lab.setRoomNo(900_000 + (int) (Math.random() * 90_000));
            lab.setLabName("Concurrent assignment test lab");
            lab.setCapacityOfStudents(10);
            lab.setFloor(seededLab.getFloor());
            roomRepository.saveAndFlush(lab);

            EquipmentEntity equipment = new EquipmentEntity();
            equipment.setAssetTag("CONCURRENT-" + UUID.randomUUID());
            equipment.setCategory(EquipmentCategory.OTHER);
            equipment.setEquipmentName("Concurrent assignment test equipment");
            equipment.setStatus(EquipmentStatus.OPERATIONAL);
            equipmentRepository.saveAndFlush(equipment);
            return new Fixture(equipment.getId(), lab.getId());
        });
    }

    private void cleanup(Fixture fixture) {
        transactionTemplate.executeWithoutResult(status -> {
            List<EquipmentAllocationEntity> allocations =
                    allocationRepository.findAllByEquipment_IdOrderByAllocatedAtDescIdDesc(
                            fixture.equipmentId());
            allocationRepository.deleteAll(allocations);
            allocationRepository.flush();
            equipmentRepository.deleteById(fixture.equipmentId());
            equipmentRepository.flush();
            roomRepository.deleteById(fixture.labId());
            roomRepository.flush();
        });
    }

    private record Fixture(Long equipmentId, Long labId) {
    }
}
