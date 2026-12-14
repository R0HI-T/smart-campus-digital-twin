package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartcampus.smart_campus.entity.LabEntity;
import com.smartcampus.smart_campus.entity.RoomBookingEntity;
import com.smartcampus.smart_campus.entity.RoomBookingRepository;
import com.smartcampus.smart_campus.entity.RoomBookingStatus;
import com.smartcampus.smart_campus.entity.RoomRepository;
import java.util.List;
import java.util.UUID;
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
class RoomBookingApiIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RoomBookingRepository bookingRepository;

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
    void createsRetrievesAndIdempotentlyCancelsBooking() throws Exception {
        RoomFixture room = createRoom();
        Long bookingId = null;
        try {
            MvcResult created = mockMvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    room.roomId(),
                                    "Database systems",
                                    "2030-01-01T09:00:00Z",
                                    "2030-01-01T10:00:00Z",
                                    "student-42")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.roomId").value(room.roomId()))
                    .andExpect(jsonPath("$.title").value("Database systems"))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.bookedBy").value("Authenticated Integration Admin"))
                    .andReturn();

            String createdBody = created.getResponse().getContentAsString();
            bookingId = ((Number) JsonPath.read(createdBody, "$.id")).longValue();
            assertNotNull(JsonPath.read(createdBody, "$.createdAt"));
            assertNotNull(JsonPath.read(createdBody, "$.updatedAt"));

            mockMvc.perform(get("/api/bookings/{id}", bookingId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(bookingId))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));

            mockMvc.perform(post("/api/bookings/{id}/cancel", bookingId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
            mockMvc.perform(post("/api/bookings/{id}/cancel", bookingId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));

            RoomBookingEntity persisted = bookingRepository.findById(bookingId).orElseThrow();
            assertEquals(RoomBookingStatus.CANCELLED, persisted.getStatus());
            assertEquals(room.roomId(), persisted.getRoom().getId());
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void returnsNotFoundForMissingRoomAndBookingAndBadRequestForInvalidInput()
            throws Exception {
        RoomFixture room = createRoom();
        try {
            mockMvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    2_000_000_000L,
                                    "Missing room",
                                    "2030-02-01T09:00:00Z",
                                    "2030-02-01T10:00:00Z",
                                    null)))
                    .andExpect(status().isNotFound());

            mockMvc.perform(get("/api/bookings/{id}", 2_000_000_000L))
                    .andExpect(status().isNotFound());
            mockMvc.perform(post("/api/bookings/{id}/cancel", 2_000_000_000L))
                    .andExpect(status().isNotFound());

            mockMvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    room.roomId(),
                                    "Invalid range",
                                    "2030-02-01T10:00:00Z",
                                    "2030-02-01T10:00:00Z",
                                    null)))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"roomId":%d,"title":" ","startAt":"2030-02-01T09:00:00Z",
                                     "endAt":"2030-02-01T10:00:00Z"}
                                    """.formatted(room.roomId())))
                    .andExpect(status().isBadRequest());
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void detectsExactPartialAndContainedOverlapsButAllowsAdjacentBookings()
            throws Exception {
        RoomFixture room = createRoom();
        try {
            assertEquals(201, createBooking(room.roomId(), "Original",
                    "2030-03-01T09:00:00Z", "2030-03-01T11:00:00Z"));

            assertConflict(room.roomId(), "Exact", "2030-03-01T09:00:00Z",
                    "2030-03-01T11:00:00Z");
            assertConflict(room.roomId(), "Partial", "2030-03-01T10:00:00Z",
                    "2030-03-01T12:00:00Z");
            assertConflict(room.roomId(), "Contained request", "2030-03-01T09:30:00Z",
                    "2030-03-01T10:30:00Z");
            assertConflict(room.roomId(), "Containing request", "2030-03-01T08:00:00Z",
                    "2030-03-01T12:00:00Z");

            assertEquals(201, createBooking(room.roomId(), "Before",
                    "2030-03-01T08:00:00Z", "2030-03-01T09:00:00Z"));
            assertEquals(201, createBooking(room.roomId(), "After",
                    "2030-03-01T11:00:00Z", "2030-03-01T12:00:00Z"));
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void cancelledBookingDoesNotBlockItsFormerTimeRange() throws Exception {
        RoomFixture room = createRoom();
        try {
            Long originalId = createBookingId(
                    room.roomId(),
                    "Cancelled slot",
                    "2030-04-01T09:00:00Z",
                    "2030-04-01T10:00:00Z");
            mockMvc.perform(post("/api/bookings/{id}/cancel", originalId))
                    .andExpect(status().isOk());

            assertEquals(201, createBooking(room.roomId(), "Reused slot",
                    "2030-04-01T09:00:00Z", "2030-04-01T10:00:00Z"));
            assertEquals(2, bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(
                    room.roomId()).size());
        } finally {
            cleanup(room.roomId());
        }
    }

    @Test
    void differentRoomsCanHaveOverlappingBookings() throws Exception {
        RoomFixture firstRoom = createRoom();
        RoomFixture secondRoom = createRoom();
        try {
            assertEquals(201, createBooking(firstRoom.roomId(), "Room one",
                    "2030-05-01T09:00:00Z", "2030-05-01T10:00:00Z"));
            assertEquals(201, createBooking(secondRoom.roomId(), "Room two",
                    "2030-05-01T09:00:00Z", "2030-05-01T10:00:00Z"));
        } finally {
            cleanup(firstRoom.roomId());
            cleanup(secondRoom.roomId());
        }
    }

    private int createBooking(Long roomId, String title, String startAt, String endAt)
            throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(roomId, title, startAt, endAt, null)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private Long createBookingId(
            Long roomId,
            String title,
            String startAt,
            String endAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(roomId, title, startAt, endAt, null)))
                .andExpect(status().isCreated())
                .andReturn();
        String response = result.getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private void assertConflict(Long roomId, String title, String startAt, String endAt)
            throws Exception {
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(roomId, title, startAt, endAt, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    private RoomFixture createRoom() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity room = new LabEntity();
            room.setRoomNo(uniqueRoomNumber());
            room.setLabName("Room booking API test " + UUID.randomUUID());
            room.setCapacityOfStudents(20);
            room.setFloor(seededLab.getFloor());
            roomRepository.saveAndFlush(room);
            return new RoomFixture(room.getId());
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

    private static int uniqueRoomNumber() {
        return 820_000 + (int) (Math.random() * 100_000);
    }

    private record RoomFixture(Long roomId) {
    }
}
