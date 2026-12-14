package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomBookingEntity;
import com.smartcampus.smart_campus.entity.RoomBookingRepository;
import com.smartcampus.smart_campus.entity.RoomBookingStatus;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.entity.RoomType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class RoomBookingManagementIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RoomBookingRepository bookingRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private TransactionTemplate transactionTemplate;
    private MockMvc mockMvc;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        mockMvc = AuthenticatedMockMvc.build(webApplicationContext);
    }

    @AfterEach
    void cleanUpAuthenticationAccount() {
        AuthenticatedMockMvc.cleanup(webApplicationContext);
    }

    @Test
    void listsAllHistoryAndFiltersByOverlappingDateRangeInStartOrder() throws Exception {
        RoomFixture room = createRoom();
        try {
            Long late = createBooking(room.roomId(), "Late", "2031-01-01T10:00:00Z",
                    "2031-01-01T11:00:00Z");
            Long early = createBooking(room.roomId(), "Early", "2031-01-01T08:00:00Z",
                    "2031-01-01T09:00:00Z");
            Long cancelled = createBooking(room.roomId(), "Cancelled", "2031-01-01T09:00:00Z",
                    "2031-01-01T10:00:00Z");
            mockMvc.perform(post("/api/bookings/{id}/cancel", cancelled))
                    .andExpect(status().isOk());

            MvcResult all = mockMvc.perform(get("/api/rooms/{roomId}/bookings", room.roomId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[1].status").value("CANCELLED"))
                    .andReturn();
            List<?> allIds = JsonPath.read(all.getResponse().getContentAsString(), "$[*].id");
            assertEquals(List.of(early, cancelled, late), toLongs(allIds));

            MvcResult filtered = mockMvc.perform(
                            get("/api/rooms/{roomId}/bookings", room.roomId())
                                    .param("from", "2031-01-01T08:30:00Z")
                                    .param("to", "2031-01-01T09:30:00Z"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[1].status").value("CANCELLED"))
                    .andReturn();
            List<?> filteredIds =
                    JsonPath.read(filtered.getResponse().getContentAsString(), "$[*].id");
            assertEquals(List.of(early, cancelled), toLongs(filteredIds));

            mockMvc.perform(get("/api/rooms/{roomId}/bookings", room.roomId())
                            .param("from", "2031-01-01T08:30:00Z"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/rooms/{roomId}/bookings", room.roomId())
                            .param("from", "2031-01-01T10:00:00Z")
                            .param("to", "2031-01-01T10:00:00Z"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/rooms/{roomId}/bookings", 2_000_000_000L))
                    .andExpect(status().isNotFound());
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void availabilityUsesConfirmedHalfOpenIntervalsAndValidatesInputs() throws Exception {
        RoomFixture room = createRoom();
        try {
            Long bookingId = createBooking(room.roomId(), "Availability",
                    "2031-02-01T09:00:00Z", "2031-02-01T10:00:00Z");

            mockMvc.perform(get("/api/rooms/{roomId}/availability", room.roomId())
                            .param("startAt", "2031-02-01T08:00:00Z")
                            .param("endAt", "2031-02-01T09:00:00Z"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.roomId").value(room.roomId()))
                    .andExpect(jsonPath("$.startAt").value("2031-02-01T08:00:00Z"))
                    .andExpect(jsonPath("$.endAt").value("2031-02-01T09:00:00Z"))
                    .andExpect(jsonPath("$.available").value(true));
            mockMvc.perform(get("/api/rooms/{roomId}/availability", room.roomId())
                            .param("startAt", "2031-02-01T09:30:00Z")
                            .param("endAt", "2031-02-01T10:30:00Z"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.available").value(false));
            mockMvc.perform(get("/api/rooms/{roomId}/availability", room.roomId())
                            .param("startAt", "2031-02-01T10:00:00Z")
                            .param("endAt", "2031-02-01T11:00:00Z"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.available").value(true));

            mockMvc.perform(post("/api/bookings/{id}/cancel", bookingId))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/rooms/{roomId}/availability", room.roomId())
                            .param("startAt", "2031-02-01T09:00:00Z")
                            .param("endAt", "2031-02-01T10:00:00Z"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.available").value(true));

            mockMvc.perform(get("/api/rooms/{roomId}/availability", room.roomId())
                            .param("startAt", "not-a-timestamp")
                            .param("endAt", "2031-02-01T10:00:00Z"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/rooms/{roomId}/availability", room.roomId())
                            .param("startAt", "2031-02-01T10:00:00Z")
                            .param("endAt", "2031-02-01T09:00:00Z"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/rooms/{roomId}/availability", 2_000_000_000L)
                            .param("startAt", "2031-02-01T09:00:00Z")
                            .param("endAt", "2031-02-01T10:00:00Z"))
                    .andExpect(status().isNotFound());
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void availableRoomSearchExcludesOnlyConfirmedOverlapsAndIncludesRoomDetails()
            throws Exception {
        RoomFixture available = createRoom();
        RoomFixture confirmed = createRoom();
        RoomFixture cancelledOnly = createRoom();
        RoomFixture outsideRange = createRoom();
        try {
            createBooking(confirmed.roomId(), "Confirmed overlap",
                    "2031-03-01T09:00:00Z", "2031-03-01T10:00:00Z");
            Long cancelledId = createBooking(cancelledOnly.roomId(), "Cancelled overlap",
                    "2031-03-01T09:00:00Z", "2031-03-01T10:00:00Z");
            mockMvc.perform(post("/api/bookings/{id}/cancel", cancelledId))
                    .andExpect(status().isOk());
            createBooking(outsideRange.roomId(), "Adjacent booking",
                    "2031-03-01T10:00:00Z", "2031-03-01T11:00:00Z");

            Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class)
                    .getStatistics();
            boolean statisticsWereEnabled = statistics.isStatisticsEnabled();
            statistics.setStatisticsEnabled(true);
            statistics.clear();
            MvcResult result;
            try {
                result = mockMvc.perform(get("/api/rooms/available")
                                .param("startAt", "2031-03-01T09:00:00Z")
                                .param("endAt", "2031-03-01T10:00:00Z"))
                        .andExpect(status().isOk())
                        .andReturn();
                assertEquals(2L, statistics.getPrepareStatementCount());
            } finally {
                statistics.clear();
                statistics.setStatisticsEnabled(statisticsWereEnabled);
            }
            List<Map<String, Object>> rooms =
                    JsonPath.read(result.getResponse().getContentAsString(), "$");
            assertTrue(containsRoom(rooms, available.roomId()));
            assertFalse(containsRoom(rooms, confirmed.roomId()));
            assertTrue(containsRoom(rooms, cancelledOnly.roomId()));
            assertTrue(containsRoom(rooms, outsideRange.roomId()));

            Map<String, Object> details = rooms.stream()
                    .filter(room -> ((Number) room.get("roomId")).longValue()
                            == available.roomId())
                    .findFirst()
                    .orElseThrow();
            assertEquals(available.roomNo(), ((Number) details.get("roomNo")).intValue());
            assertEquals("LAB", details.get("roomType"));
            assertEquals(available.floorNo(), ((Number) details.get("floorNo")).intValue());
            assertNotNull(details.get("building"));

            mockMvc.perform(get("/api/rooms/available")
                            .param("startAt", "2031-03-01T09:30:00Z")
                            .param("endAt", "2031-03-01T10:30:00Z"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.roomId == " + outsideRange.roomId() + ")]")
                            .doesNotExist());
            mockMvc.perform(get("/api/rooms/available")
                            .param("startAt", "2031-03-01T10:00:00Z")
                            .param("endAt", "2031-03-01T09:00:00Z"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/rooms/available")
                            .param("startAt", "bad")
                            .param("endAt", "2031-03-01T10:00:00Z"))
                    .andExpect(status().isBadRequest());
        } finally {
            cleanup(available.roomId());
            cleanup(confirmed.roomId());
            cleanup(cancelledOnly.roomId());
            cleanup(outsideRange.roomId());
        }
    }

    @Test
    void reschedulesAndMovesBookingsWithoutChangingIdentityOrCreationTime()
            throws Exception {
        RoomFixture source = createRoom();
        RoomFixture destination = createRoom();
        try {
            Long bookingId = createBooking(source.roomId(), "Original",
                    "2031-04-01T09:00:00Z", "2031-04-01T10:00:00Z");
            String before = mockMvc.perform(get("/api/bookings/{id}", bookingId))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            String originalCreatedAt = JsonPath.read(before, "$.createdAt");
            Instant originalUpdatedAt =
                    Instant.parse(JsonPath.read(before, "$.updatedAt"));

            MvcResult changed = reschedule(
                    bookingId,
                    source.roomId(),
                    "Updated title",
                    "2031-04-01T11:00:00Z",
                    "2031-04-01T12:00:00Z",
                    "staff-12")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(bookingId))
                    .andExpect(jsonPath("$.roomId").value(source.roomId()))
                    .andExpect(jsonPath("$.title").value("Updated title"))
                    .andExpect(jsonPath("$.bookedBy").value("Authenticated Integration Admin"))
                    .andReturn();
            String changedBody = changed.getResponse().getContentAsString();
            assertEquals(originalCreatedAt, JsonPath.read(changedBody, "$.createdAt"));
            assertTrue(Instant.parse(JsonPath.read(changedBody, "$.updatedAt"))
                    .isAfter(originalUpdatedAt));

            reschedule(
                    bookingId,
                    destination.roomId(),
                    "Moved booking",
                    "2031-04-01T12:00:00Z",
                    "2031-04-01T13:00:00Z",
                    null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(bookingId))
                    .andExpect(jsonPath("$.roomId").value(destination.roomId()))
                    .andExpect(jsonPath("$.createdAt").value(originalCreatedAt));

            createBooking(destination.roomId(), "Conflicting booking",
                    "2031-04-01T14:00:00Z", "2031-04-01T15:00:00Z");
            reschedule(
                    bookingId,
                    destination.roomId(),
                    "Conflict",
                    "2031-04-01T14:00:00Z",
                    "2031-04-01T15:00:00Z",
                    null)
                    .andExpect(status().isConflict());

            reschedule(
                    bookingId,
                    destination.roomId(),
                    "Adjacent",
                    "2031-04-01T13:00:00Z",
                    "2031-04-01T14:00:00Z",
                    null)
                    .andExpect(status().isOk());
            reschedule(
                    bookingId,
                    destination.roomId(),
                    "Self excluded",
                    "2031-04-01T13:00:00Z",
                    "2031-04-01T14:00:00Z",
                    null)
                    .andExpect(status().isOk());

            assertEquals(bookingId, bookingRepository.findById(bookingId).orElseThrow().getId());
        } finally {
            cleanup(source.roomId());
            cleanup(destination.roomId());
        }
    }

    @Test
    void rejectsInvalidCancelledAndMissingReschedules() throws Exception {
        RoomFixture room = createRoom();
        try {
            Long cancelledId = createBooking(room.roomId(), "Cancelled",
                    "2031-05-01T09:00:00Z", "2031-05-01T10:00:00Z");
            mockMvc.perform(post("/api/bookings/{id}/cancel", cancelledId))
                    .andExpect(status().isOk());

            reschedule(
                    cancelledId,
                    room.roomId(),
                    "Do not reactivate",
                    "2031-05-01T10:00:00Z",
                    "2031-05-01T11:00:00Z",
                    null)
                    .andExpect(status().isConflict());
            reschedule(
                    cancelledId,
                    2_000_000_000L,
                    "Missing destination",
                    "2031-05-01T10:00:00Z",
                    "2031-05-01T11:00:00Z",
                    null)
                    .andExpect(status().isNotFound());
            reschedule(
                    2_000_000_000L,
                    room.roomId(),
                    "Missing booking",
                    "2031-05-01T10:00:00Z",
                    "2031-05-01T11:00:00Z",
                    null)
                    .andExpect(status().isNotFound());
            reschedule(
                    cancelledId,
                    room.roomId(),
                    "Invalid range",
                    "2031-05-01T10:00:00Z",
                    "2031-05-01T10:00:00Z",
                    null)
                    .andExpect(status().isBadRequest());

            assertEquals(
                    RoomBookingStatus.CANCELLED,
                    bookingRepository.findById(cancelledId).orElseThrow().getStatus());
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void preventsRoomDeletionForConfirmedAndCancelledBookingHistory() throws Exception {
        RoomFixture confirmed = createRoom();
        RoomFixture cancelled = createRoom();
        try {
            Long confirmedId = createBooking(confirmed.roomId(), "Confirmed history",
                    "2031-06-01T09:00:00Z", "2031-06-01T10:00:00Z");
            Long cancelledId = createBooking(cancelled.roomId(), "Cancelled history",
                    "2031-06-01T09:00:00Z", "2031-06-01T10:00:00Z");
            mockMvc.perform(post("/api/bookings/{id}/cancel", cancelledId))
                    .andExpect(status().isOk());

            mockMvc.perform(delete("/api/rooms/{roomNo}", confirmed.roomNo()))
                    .andExpect(status().isConflict());
            mockMvc.perform(delete("/api/rooms/{roomNo}", cancelled.roomNo()))
                    .andExpect(status().isConflict());

            assertTrue(roomRepository.existsById(confirmed.roomId()));
            assertTrue(roomRepository.existsById(cancelled.roomId()));
            assertTrue(bookingRepository.existsById(confirmedId));
            assertTrue(bookingRepository.existsById(cancelledId));
        } finally {
            cleanup(confirmed.roomId());
            cleanup(cancelled.roomId());
        }
    }

    private MvcResult createBookingResult(
            Long roomId,
            String title,
            String startAt,
            String endAt,
            String bookedBy) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(roomId, title, startAt, endAt, bookedBy)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private Long createBooking(
            Long roomId,
            String title,
            String startAt,
            String endAt) throws Exception {
        String response = createBookingResult(roomId, title, startAt, endAt, null)
                .getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private org.springframework.test.web.servlet.ResultActions reschedule(
            Long bookingId,
            Long roomId,
            String title,
            String startAt,
            String endAt,
            String bookedBy) throws Exception {
        return mockMvc.perform(put("/api/bookings/{id}", bookingId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson(roomId, title, startAt, endAt, bookedBy)));
    }

    private RoomFixture createRoom() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity room = new LabEntity();
            room.setRoomNo(uniqueRoomNumber());
            room.setLabName("Room booking management test " + UUID.randomUUID());
            room.setCapacityOfStudents(20);
            room.setRoomType(RoomType.LAB);
            room.setFloor(seededLab.getFloor());
            roomRepository.saveAndFlush(room);
            return new RoomFixture(
                    room.getId(),
                    room.getRoomNo(),
                    room.getFloor().getFloorNo());
        });
    }

    private void cleanup(Long roomId) {
        transactionTemplate.executeWithoutResult(status -> {
            List<RoomBookingEntity> bookings =
                    bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(roomId);
            bookingRepository.deleteAll(bookings);
            bookingRepository.flush();
            roomRepository.deleteById(roomId);
            roomRepository.flush();
        });
    }

    private static String requestJson(
            Long roomId,
            String title,
            String startAt,
            String endAt,
            String bookedBy) {
        String bookedByJson = bookedBy == null ? "null" : "\"" + bookedBy + "\"";
        return """
                {"roomId":%d,"title":"%s","startAt":"%s","endAt":"%s","bookedBy":%s}
                """.formatted(roomId, title, startAt, endAt, bookedByJson);
    }

    private static boolean containsRoom(List<Map<String, Object>> rooms, Long roomId) {
        return rooms.stream()
                .anyMatch(room -> ((Number) room.get("roomId")).longValue() == roomId);
    }

    private static List<Long> toLongs(List<?> values) {
        return values.stream().map(value -> ((Number) value).longValue()).toList();
    }

    private static int uniqueRoomNumber() {
        return 820_000 + (int) (Math.random() * 100_000);
    }

    private record RoomFixture(Long roomId, int roomNo, int floorNo) {
    }
}
