package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomBookingEntity;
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
class RoomBookingManagementConcurrencyIntegrationTest {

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
    void competingCreationAndReschedulingCannotDoubleBookDestinationRoom() throws Exception {
        Long destinationRoomId = createRoom();
        Long sourceRoomId = createRoom();
        MockMvc mockMvc = AuthenticatedMockMvc.build(webApplicationContext);
        Long bookingId = createBooking(
                mockMvc,
                sourceRoomId,
                "Existing reservation",
                "2032-01-01T09:00:00Z",
                "2032-01-01T10:00:00Z");
        String createRequest = requestJson(
                destinationRoomId,
                "Competing creation",
                "2032-01-01T09:00:00Z",
                "2032-01-01T10:00:00Z");
        String rescheduleRequest = requestJson(
                destinationRoomId,
                "Competing move",
                "2032-01-01T09:00:00Z",
                "2032-01-01T10:00:00Z");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> create = executor.submit(
                    () -> send(mockMvc, "POST", "/api/bookings", createRequest, ready, start));
            Future<Integer> reschedule = executor.submit(
                    () -> send(
                            mockMvc,
                            "PUT",
                            "/api/bookings/" + bookingId,
                            rescheduleRequest,
                            ready,
                            start));
            List<Integer> statuses = startTogether(ready, start, create, reschedule);

            assertEquals(
                    1,
                    statuses.stream().filter(status -> status == 409).count(),
                    "Concurrent request statuses: " + statuses);
            assertEquals(
                    1,
                    statuses.stream().filter(status -> status == 201 || status == 200).count());
            assertEquals(
                    1,
                    bookingRepository.findAllByRoom_IdAndStatusOrderByStartAtAscIdAsc(
                                    destinationRoomId, RoomBookingStatus.CONFIRMED)
                            .size());
        } finally {
            shutdown(executor, start);
            cleanup(destinationRoomId, sourceRoomId);
        }
    }

    @Test
    void oppositeDirectionRoomMovesCompleteWithoutDeadlock() throws Exception {
        Long firstRoomId = createRoom();
        Long secondRoomId = createRoom();
        MockMvc mockMvc = AuthenticatedMockMvc.build(webApplicationContext);
        Long firstBookingId = createBooking(
                mockMvc,
                firstRoomId,
                "First room booking",
                "2032-02-01T09:00:00Z",
                "2032-02-01T10:00:00Z");
        Long secondBookingId = createBooking(
                mockMvc,
                secondRoomId,
                "Second room booking",
                "2032-02-01T11:00:00Z",
                "2032-02-01T12:00:00Z");

        String firstMove = requestJson(
                secondRoomId,
                "First moved",
                "2032-02-01T09:00:00Z",
                "2032-02-01T10:00:00Z");
        String secondMove = requestJson(
                firstRoomId,
                "Second moved",
                "2032-02-01T11:00:00Z",
                "2032-02-01T12:00:00Z");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(
                    () -> send(
                            mockMvc,
                            "PUT",
                            "/api/bookings/" + firstBookingId,
                            firstMove,
                            ready,
                            start));
            Future<Integer> second = executor.submit(
                    () -> send(
                            mockMvc,
                            "PUT",
                            "/api/bookings/" + secondBookingId,
                            secondMove,
                            ready,
                            start));
            List<Integer> statuses = startTogether(ready, start, first, second);

            assertEquals(List.of(200, 200), statuses.stream().sorted().toList());
            assertEquals(
                    secondRoomId,
                    bookingRepository.findById(firstBookingId).orElseThrow().getRoom().getId());
            assertEquals(
                    firstRoomId,
                    bookingRepository.findById(secondBookingId).orElseThrow().getRoom().getId());
        } finally {
            shutdown(executor, start);
            cleanup(firstRoomId, secondRoomId);
        }
    }

    @Test
    void concurrentMovesOfOneBookingRejectAStaleSourceRoom() throws Exception {
        Long sourceRoomId = createRoom();
        Long firstDestinationId = createRoom();
        Long secondDestinationId = createRoom();
        MockMvc mockMvc = AuthenticatedMockMvc.build(webApplicationContext);
        Long bookingId = createBooking(
                mockMvc,
                sourceRoomId,
                "Concurrently moved booking",
                "2032-03-01T09:00:00Z",
                "2032-03-01T10:00:00Z");
        String firstMove = requestJson(
                firstDestinationId,
                "First move",
                "2032-03-01T11:00:00Z",
                "2032-03-01T12:00:00Z");
        String secondMove = requestJson(
                secondDestinationId,
                "Second move",
                "2032-03-01T11:00:00Z",
                "2032-03-01T12:00:00Z");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(
                    () -> send(
                            mockMvc,
                            "PUT",
                            "/api/bookings/" + bookingId,
                            firstMove,
                            ready,
                            start));
            Future<Integer> second = executor.submit(
                    () -> send(
                            mockMvc,
                            "PUT",
                            "/api/bookings/" + bookingId,
                            secondMove,
                            ready,
                            start));
            List<Integer> statuses = startTogether(ready, start, first, second);

            assertEquals(1, statuses.stream().filter(status -> status == 200).count());
            assertEquals(1, statuses.stream().filter(status -> status == 409).count());
            RoomBookingEntity persisted = bookingRepository.findById(bookingId).orElseThrow();
            assertTrue(List.of(firstDestinationId, secondDestinationId)
                    .contains(persisted.getRoom().getId()));
        } finally {
            shutdown(executor, start);
            cleanup(sourceRoomId, firstDestinationId, secondDestinationId);
        }
    }

    private List<Integer> startTogether(
            CountDownLatch ready,
            CountDownLatch start,
            Future<Integer> first,
            Future<Integer> second) throws Exception {
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        start.countDown();
        return List.of(
                first.get(20, TimeUnit.SECONDS),
                second.get(20, TimeUnit.SECONDS));
    }

    private int send(
            MockMvc mockMvc,
            String method,
            String path,
            String body,
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent booking requests.");
        }
        var request = switch (method) {
            case "POST" -> post(path);
            case "PUT" -> put(path);
            default -> throw new IllegalArgumentException("Unsupported test HTTP method: " + method);
        };
        return mockMvc.perform(request
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private Long createBooking(
            MockMvc mockMvc,
            Long roomId,
            String title,
            String startAt,
            String endAt) throws Exception {
        String response = mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(roomId, title, startAt, endAt)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private Long createRoom() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity room = new LabEntity();
            room.setRoomNo(870_000 + (int) (Math.random() * 100_000));
            room.setLabName("Concurrent room move test " + UUID.randomUUID());
            room.setCapacityOfStudents(20);
            room.setFloor(seededLab.getFloor());
            roomRepository.saveAndFlush(room);
            return room.getId();
        });
    }

    private void cleanup(Long... roomIds) {
        transactionTemplate.executeWithoutResult(status -> {
            for (Long roomId : roomIds) {
                bookingRepository.deleteAll(
                        bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(roomId));
            }
            bookingRepository.flush();
            for (Long roomId : roomIds) {
                roomRepository.deleteById(roomId);
            }
            roomRepository.flush();
        });
    }

    private void shutdown(ExecutorService executor, CountDownLatch start) {
        start.countDown();
        executor.shutdownNow();
        try {
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static String requestJson(
            Long roomId,
            String title,
            String startAt,
            String endAt) {
        return """
                {"roomId":%d,"title":"%s","startAt":"%s","endAt":"%s","bookedBy":null}
                """.formatted(roomId, title, startAt, endAt);
    }
}
