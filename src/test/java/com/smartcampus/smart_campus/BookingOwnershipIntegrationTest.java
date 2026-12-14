package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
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
import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import com.smartcampus.smart_campus.entity.UserRole;
import com.smartcampus.smart_campus.security.JwtProperties;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class BookingOwnershipIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RoomBookingRepository bookingRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    private TransactionTemplate transactionTemplate;
    private MockMvc mockMvc;
    private Long roomId;
    private UserAccountEntity admin;
    private UserAccountEntity faculty;
    private UserAccountEntity student;
    private UserAccountEntity otherStudent;
    private UserAccountEntity disabledStudent;
    private final Map<Long, String> tokens = new java.util.HashMap<>();
    private final List<UserAccountEntity> accounts = new ArrayList<>();

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        admin = createAccount(UserRole.ADMIN, "Admin Owner");
        faculty = createAccount(UserRole.FACULTY, "Faculty Owner");
        student = createAccount(UserRole.STUDENT, "Student Owner");
        otherStudent = createAccount(UserRole.STUDENT, "Other Student");
        disabledStudent = createAccount(UserRole.STUDENT, "Disabled Student");
        roomId = createRoom();
    }

    @AfterEach
    void cleanUp() {
        transactionTemplate.executeWithoutResult(status -> {
            if (roomId != null) {
                bookingRepository.deleteAll(
                        bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(roomId));
                bookingRepository.flush();
                roomRepository.deleteById(roomId);
                roomRepository.flush();
            }
            for (UserAccountEntity account : accounts) {
                userAccountRepository.deleteById(account.getId());
            }
            userAccountRepository.flush();
            });
        accounts.clear();
        tokens.clear();
    }

    @Test
    void bookingCreationUsesAuthenticatedAccountAndIgnoresClientIdentityFields()
            throws Exception {
        assertCreatedFor(student, "2035-01-01T09:00:00Z", "2035-01-01T10:00:00Z", true);
        assertCreatedFor(faculty, "2035-01-01T11:00:00Z", "2035-01-01T12:00:00Z", false);
        assertCreatedFor(admin, "2035-01-01T13:00:00Z", "2035-01-01T14:00:00Z", false);
    }

    @Test
    void usersCannotReadAnotherUsersOrHistoricalBookingsButAdminCan()
            throws Exception {
        Long ownedBookingId = createBooking(
                student, "Owned booking", "2035-02-01T09:00:00Z", "2035-02-01T10:00:00Z");
        Long historicalBookingId = createLegacyBooking(
                "Historical booking", "2035-02-01T11:00:00Z", "2035-02-01T12:00:00Z");

        request(student, get("/api/bookings/{id}", ownedBookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Owned booking"));

        MvcResult forbiddenOwner = request(otherStudent, get("/api/bookings/{id}", ownedBookingId))
                .andExpect(status().isNotFound())
                .andReturn();
        MvcResult missing = request(otherStudent, get("/api/bookings/{id}", 2_000_000_000L))
                .andExpect(status().isNotFound())
                .andReturn();
        String missingError = JsonPath.read(missing.getResponse().getContentAsString(), "$.error");
        String forbiddenOwnerError =
                JsonPath.read(forbiddenOwner.getResponse().getContentAsString(), "$.error");
        assertEquals(missingError, forbiddenOwnerError);
        String missingMessage = JsonPath.read(missing.getResponse().getContentAsString(), "$.message");
        String forbiddenOwnerMessage =
                JsonPath.read(forbiddenOwner.getResponse().getContentAsString(), "$.message");
        assertEquals(missingMessage, forbiddenOwnerMessage);
        assertFalse(forbiddenOwner.getResponse().getContentAsString().contains("Owned booking"));

        request(student, get("/api/bookings/{id}", historicalBookingId))
                .andExpect(status().isNotFound());
        request(admin, get("/api/bookings/{id}", ownedBookingId))
                .andExpect(status().isOk());
        request(admin, get("/api/bookings/{id}", historicalBookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedBy").value("Legacy unverified name"));
        request(admin, put("/api/bookings/{id}", historicalBookingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(
                                roomId,
                                "Admin updated historical booking",
                                "2035-02-01T13:00:00Z",
                                "2035-02-01T14:00:00Z",
                                "Must be ignored",
                                null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedBy").value("Legacy unverified name"));
        request(admin, post("/api/bookings/{id}/cancel", historicalBookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        RoomBookingEntity historical = bookingRepository.findById(historicalBookingId).orElseThrow();
        assertNull(historical.getOwner());
        assertEquals("Legacy unverified name", historical.getBookedBy());
    }

    @Test
    void roomHistoryFiltersByOwnerAndPreservesDateOrderingAndCancelledBookings()
            throws Exception {
        Long first = createBooking(
                student, "Student first", "2035-03-01T09:00:00Z", "2035-03-01T10:00:00Z");
        Long other = createBooking(
                otherStudent, "Other student", "2035-03-01T10:00:00Z", "2035-03-01T11:00:00Z");
        Long second = createBooking(
                student, "Student second", "2035-03-01T12:00:00Z", "2035-03-01T13:00:00Z");
        Long facultyBooking = createBooking(
                faculty, "Faculty record", "2035-03-01T13:00:00Z", "2035-03-01T14:00:00Z");
        Long historicalBooking = createLegacyBooking(
                "Historical record", "2035-03-01T14:00:00Z", "2035-03-01T15:00:00Z");
        request(student, post("/api/bookings/{id}/cancel", first))
                .andExpect(status().isOk());

        MvcResult studentHistory = request(student, get("/api/rooms/{roomId}/bookings", roomId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                .andReturn();
        assertEquals(
                List.of(first, second),
                bookingIds(studentHistory.getResponse().getContentAsString()));

        MvcResult filtered = request(
                        student,
                        get("/api/rooms/{roomId}/bookings", roomId)
                                .param("from", "2035-03-01T08:30:00Z")
                                .param("to", "2035-03-01T09:30:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                .andReturn();
        assertEquals(List.of(first), bookingIds(filtered.getResponse().getContentAsString()));

        MvcResult facultyHistory = request(faculty, get("/api/rooms/{roomId}/bookings", roomId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn();
        assertEquals(
                List.of(facultyBooking),
                bookingIds(facultyHistory.getResponse().getContentAsString()));

        MvcResult adminHistory = request(admin, get("/api/rooms/{roomId}/bookings", roomId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andReturn();
        assertEquals(
                List.of(first, other, second, facultyBooking, historicalBooking),
                bookingIds(adminHistory.getResponse().getContentAsString()));
    }

    @Test
    void usersCanMutateOnlyTheirBookingsAndOwnershipAndDisplayNameRemainServerControlled()
            throws Exception {
        Long studentBooking = createBooking(
                student, "Student reservation", "2035-04-01T09:00:00Z", "2035-04-01T10:00:00Z");

        request(student, put("/api/bookings/{id}", studentBooking)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(
                                roomId,
                                "Student rescheduled",
                                "2035-04-01T11:00:00Z",
                                "2035-04-01T12:00:00Z",
                                "Forged display name",
                                otherStudent.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedBy").value(student.getDisplayName()));

        request(otherStudent, put("/api/bookings/{id}", studentBooking)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(
                                roomId,
                                "Unauthorized change",
                                "2035-04-01T13:00:00Z",
                                "2035-04-01T14:00:00Z",
                                "Attacker",
                                null)))
                .andExpect(status().isNotFound());
        request(otherStudent, post("/api/bookings/{id}/cancel", studentBooking))
                .andExpect(status().isNotFound());

        RoomBookingEntity unchanged = bookingRepository.findById(studentBooking).orElseThrow();
        assertEquals("Student rescheduled", unchanged.getTitle());
        assertEquals(Instant.parse("2035-04-01T11:00:00Z"), unchanged.getStartAt());
        assertEquals(student.getId(), unchanged.getOwner().getId());
        assertEquals(student.getDisplayName(), unchanged.getBookedBy());
        assertEquals(RoomBookingStatus.CONFIRMED, unchanged.getStatus());

        request(admin, put("/api/bookings/{id}", studentBooking)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(
                                roomId,
                                "Admin rescheduled",
                                "2035-04-01T15:00:00Z",
                                "2035-04-01T16:00:00Z",
                                "Admin cannot rewrite owner",
                                null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedBy").value(student.getDisplayName()));
        request(admin, post("/api/bookings/{id}/cancel", studentBooking))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        Long facultyBooking = createBooking(
                faculty, "Faculty reservation", "2035-04-02T09:00:00Z", "2035-04-02T10:00:00Z");
        request(faculty, get("/api/bookings/{id}", facultyBooking))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Faculty reservation"));
        request(faculty, put("/api/bookings/{id}", facultyBooking)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(
                                roomId,
                                "Faculty rescheduled",
                                "2035-04-02T11:00:00Z",
                                "2035-04-02T12:00:00Z",
                                "Forged faculty name",
                                null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedBy").value(faculty.getDisplayName()));
        request(faculty, post("/api/bookings/{id}/cancel", facultyBooking))
                .andExpect(status().isOk());
    }

    @Test
    void missingInvalidAndDisabledAuthenticationCannotAccessBookingApis()
            throws Exception {
        Long bookingId = createBooking(
                disabledStudent,
                "Disabled owner booking",
                "2035-05-01T09:00:00Z",
                "2035-05-01T10:00:00Z");
        disabledStudent.setEnabled(false);
        userAccountRepository.saveAndFlush(disabledStudent);

        mockMvc.perform(get("/api/bookings/{id}", bookingId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/bookings/{id}", bookingId)
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        request(disabledStudent, get("/api/bookings/{id}", bookingId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void accountDeletionIsRestrictedWhileOwnedBookingsExist() throws Exception {
        createBooking(
                student, "Retained owner", "2035-05-02T09:00:00Z", "2035-05-02T10:00:00Z");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> userAccountRepository.deleteById(student.getId()));
        assertTrue(userAccountRepository.existsById(student.getId()));
    }

    @Test
    void concurrentCancellationAndReschedulingLeaveAConsistentCancelledBooking()
            throws Exception {
        Long bookingId = createBooking(
                student, "Concurrent reservation", "2035-06-01T09:00:00Z", "2035-06-01T10:00:00Z");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> cancel = executor.submit(() -> sendTogether(
                    student,
                    post("/api/bookings/{id}/cancel", bookingId),
                    ready,
                    start));
            Future<Integer> reschedule = executor.submit(() -> sendTogether(
                    student,
                    put("/api/bookings/{id}", bookingId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(
                                    roomId,
                                    "Concurrent reschedule",
                                    "2035-06-01T11:00:00Z",
                                    "2035-06-01T12:00:00Z",
                                    "Ignored concurrent name",
                                    null)),
                    ready,
                    start));

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int cancelStatus = cancel.get(20, TimeUnit.SECONDS);
            int rescheduleStatus = reschedule.get(20, TimeUnit.SECONDS);
            assertEquals(200, cancelStatus);
            assertTrue(
                    rescheduleStatus == 200 || rescheduleStatus == 409,
                    "Unexpected concurrent reschedule status: " + rescheduleStatus);

            RoomBookingEntity persisted = bookingRepository.findById(bookingId).orElseThrow();
            assertEquals(RoomBookingStatus.CANCELLED, persisted.getStatus());
            assertEquals(student.getId(), persisted.getOwner().getId());
            assertEquals(student.getDisplayName(), persisted.getBookedBy());
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private void assertCreatedFor(
            UserAccountEntity account,
            String startAt,
            String endAt,
            boolean includeForgedOwner) throws Exception {
        MvcResult result = request(
                        account,
                        post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJson(
                                        roomId,
                                        "Owned by " + account.getDisplayName(),
                                        startAt,
                                        endAt,
                                        "Forged bookedBy",
                                        includeForgedOwner ? otherStudent.getId() : null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookedBy").value(account.getDisplayName()))
                .andReturn();
        Long bookingId = bookingId(result.getResponse().getContentAsString());
        RoomBookingEntity persisted = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(account.getId(), persisted.getOwner().getId());
        assertEquals(account.getDisplayName(), persisted.getBookedBy());
    }

    private Long createBooking(
            UserAccountEntity account,
            String title,
            String startAt,
            String endAt) throws Exception {
        MvcResult result = request(
                        account,
                        post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJson(
                                        roomId, title, startAt, endAt, "Untrusted client name", null)))
                .andExpect(status().isCreated())
                .andReturn();
        return bookingId(result.getResponse().getContentAsString());
    }

    private Long createLegacyBooking(String title, String startAt, String endAt) {
        return transactionTemplate.execute(status -> {
            RoomBookingEntity booking = new RoomBookingEntity();
            booking.setRoom(roomRepository.findById(roomId).orElseThrow());
            booking.setTitle(title);
            booking.setStartAt(Instant.parse(startAt));
            booking.setEndAt(Instant.parse(endAt));
            booking.setStatus(RoomBookingStatus.CONFIRMED);
            booking.setBookedBy("Legacy unverified name");
            booking.setOwner(null);
            return bookingRepository.saveAndFlush(booking).getId();
        });
    }

    private UserAccountEntity createAccount(UserRole role, String displayName) {
        UserAccountEntity account = new UserAccountEntity();
        account.setEmail("booking-owner-" + UUID.randomUUID() + "@example.test");
        account.setDisplayName(displayName);
        account.setPasswordHash(passwordEncoder.encode("Ownership-Test-Password-93!"));
        account.setRole(role);
        account.setEnabled(true);
        account = userAccountRepository.saveAndFlush(account);
        accounts.add(account);
        tokens.put(account.getId(), issueToken(account));
        return account;
    }

    private String issueToken(UserAccountEntity account) {
        Instant issuedAt = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(RS256).keyId(jwtProperties.getKeyId()).build(),
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.getIssuer())
                        .subject(account.getId().toString())
                        .audience(List.of(jwtProperties.getAudience()))
                        .issuedAt(issuedAt)
                        .expiresAt(issuedAt.plusSeconds(900))
                        .claim("role", account.getRole().name())
                        .build())).getTokenValue();
    }

    private org.springframework.test.web.servlet.ResultActions request(
            UserAccountEntity account,
            MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(
                "Authorization", "Bearer " + tokens.get(account.getId())));
    }

    private int sendTogether(
            UserAccountEntity account,
            MockHttpServletRequestBuilder request,
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start booking mutations.");
        }
        return request(account, request).andReturn().getResponse().getStatus();
    }

    private Long createRoom() {
        return transactionTemplate.execute(status -> {
            LabEntity seededLab = (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
            LabEntity room = new LabEntity();
            room.setRoomNo(890_000 + (int) (Math.random() * 100_000));
            room.setLabName("Booking ownership test " + UUID.randomUUID());
            room.setCapacityOfStudents(20);
            room.setFloor(seededLab.getFloor());
            return roomRepository.saveAndFlush(room).getId();
        });
    }

    private static String requestJson(
            Long requestedRoomId,
            String title,
            String startAt,
            String endAt,
            String bookedBy,
            Long userId) {
        String identityFields = ",\"bookedBy\":\"" + bookedBy + "\"";
        if (userId != null) {
            identityFields += ",\"userId\":" + userId;
        }
        return """
                {"roomId":%d,"title":"%s","startAt":"%s","endAt":"%s"%s}
                """.formatted(requestedRoomId, title, startAt, endAt, identityFields);
    }

    private static Long bookingId(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private static List<Long> bookingIds(String response) {
        List<?> ids = JsonPath.read(response, "$[*].id");
        return ids.stream().map(id -> ((Number) id).longValue()).toList();
    }
}
