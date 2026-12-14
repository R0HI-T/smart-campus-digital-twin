package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomBookingRepository;
import com.smartcampus.smart_campus.entity.RoomBookingStatus;
import com.smartcampus.smart_campus.entity.RoomRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class RoomBookingConcurrencyIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RoomBookingRepository bookingRepository;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void cleanUpAuthenticationAccount() {
        AuthenticatedMockMvc.cleanup(webApplicationContext);
    }

    @Test
    void simultaneousOverlappingRequestsCreateOnlyOneConfirmedBooking() throws Exception {
        Long roomId = createRoom();
        MockMvc mockMvc = AuthenticatedMockMvc.build(webApplicationContext);
        String requestBody = """
                {"roomId":%d,"title":"Concurrent booking",
                 "startAt":"2030-06-01T09:00:00Z","endAt":"2030-06-01T10:00:00Z",
                 "bookedBy":null}
                """.formatted(roomId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(
                    () -> sendBooking(mockMvc, requestBody, ready, start));
            Future<Integer> second = executor.submit(
                    () -> sendBooking(mockMvc, requestBody, ready, start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Integer> responses = List.of(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS));

            assertEquals(
                    1,
                    responses.stream().filter(status -> status == 201).count(),
                    "Concurrent request statuses: " + responses);
            assertEquals(
                    1,
                    responses.stream().filter(status -> status == 409).count(),
                    "Concurrent request statuses: " + responses);
            assertEquals(
                    1,
                    bookingRepository.findAllByRoom_IdAndStatusOrderByStartAtAscIdAsc(
                                    roomId, RoomBookingStatus.CONFIRMED)
                            .size());
        } finally {
            start.countDown();
            executor.shutdownNow();
            cleanup(roomId);
        }
    }

    private int sendBooking(
            MockMvc mockMvc,
            String requestBody,
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent bookings.");
        }
        return mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private Long createRoom() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity room = new LabEntity();
            room.setRoomNo(840_000 + (int) (Math.random() * 100_000));
            room.setLabName("Concurrent room booking test " + UUID.randomUUID());
            room.setCapacityOfStudents(20);
            room.setFloor(seededLab.getFloor());
            roomRepository.saveAndFlush(room);
            return room.getId();
        });
    }

    private void cleanup(Long roomId) {
        transactionTemplate.executeWithoutResult(status -> {
            bookingRepository.deleteAll(
                    bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(roomId));
            bookingRepository.flush();
            roomRepository.deleteById(roomId);
            roomRepository.flush();
        });
    }
}
