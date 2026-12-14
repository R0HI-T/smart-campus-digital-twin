package com.smartcampus.smart_campus.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class RoomBookingRepositoryIntegrationTest {

    @Autowired
    private RoomBookingRepository bookingRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private Validator validator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private TransactionTemplate transactionTemplate;

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Test
    void persistsBookingAndRequiredRoomRelationship() {
        BookingFixture fixture = transactionTemplate.execute(status -> {
            RoomEntity room = seededRoom();
            RoomBookingEntity booking = newBooking(
                    room,
                    "DSA lab booking",
                    Instant.parse("2027-01-01T09:00:00Z"),
                    Instant.parse("2027-01-01T10:00:00Z"),
                    RoomBookingStatus.CONFIRMED,
                    "student-101");
            bookingRepository.saveAndFlush(booking);
            return new BookingFixture(booking.getId(), room.getId());
        });

        try {
            RoomBookingEntity retrieved =
                    bookingRepository.findById(fixture.bookingId()).orElseThrow();
            assertEquals(fixture.roomId(), retrieved.getRoom().getId());
            assertEquals("DSA lab booking", retrieved.getTitle());
            assertEquals(Instant.parse("2027-01-01T09:00:00Z"), retrieved.getStartAt());
            assertEquals(Instant.parse("2027-01-01T10:00:00Z"), retrieved.getEndAt());
            assertEquals(RoomBookingStatus.CONFIRMED, retrieved.getStatus());
            assertEquals("student-101", retrieved.getBookedBy());
            assertNotNull(retrieved.getCreatedAt());
            assertNotNull(retrieved.getUpdatedAt());
        } finally {
            deleteBooking(fixture.bookingId());
        }
    }

    @Test
    void persistsLifecycleTimestamps() {
        BookingFixture fixture = transactionTemplate.execute(status -> {
            RoomBookingEntity booking = newBooking(
                    seededRoom(),
                    "Lifecycle booking",
                    Instant.parse("2027-02-01T09:00:00Z"),
                    Instant.parse("2027-02-01T10:00:00Z"),
                    RoomBookingStatus.CONFIRMED,
                    null);
            bookingRepository.saveAndFlush(booking);
            return new BookingFixture(booking.getId(), booking.getRoom().getId());
        });

        try {
            RoomBookingEntity retrieved =
                    bookingRepository.findById(fixture.bookingId()).orElseThrow();
            assertNotNull(retrieved.getCreatedAt());
            assertNotNull(retrieved.getUpdatedAt());
            assertTrue(!retrieved.getUpdatedAt().isBefore(retrieved.getCreatedAt()));
        } finally {
            deleteBooking(fixture.bookingId());
        }
    }

    @Test
    void persistsCancelledStatus() {
        BookingFixture fixture = transactionTemplate.execute(status -> {
            RoomBookingEntity booking = newBooking(
                    seededRoom(),
                    "Cancelled booking",
                    Instant.parse("2027-03-01T09:00:00Z"),
                    Instant.parse("2027-03-01T10:00:00Z"),
                    RoomBookingStatus.CANCELLED,
                    "staff-20");
            bookingRepository.saveAndFlush(booking);
            return new BookingFixture(booking.getId(), booking.getRoom().getId());
        });

        try {
            RoomBookingEntity retrieved =
                    bookingRepository.findById(fixture.bookingId()).orElseThrow();
            assertEquals(RoomBookingStatus.CANCELLED, retrieved.getStatus());
        } finally {
            deleteBooking(fixture.bookingId());
        }
    }

    @Test
    void rejectsStartAtEqualToEndAt() {
        Long roomId = transactionTemplate.execute(
                status -> seededRoom().getId());
        Instant timestamp = Instant.parse("2027-04-01T09:00:00Z");

        assertThrows(
                DataAccessException.class,
                () -> jdbcTemplate.update(
                        "INSERT INTO room_booking "
                                + "(room_id, title, start_at, end_at, booking_status, "
                                + "booked_by, created_at, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        roomId,
                        "Invalid equal range",
                        Timestamp.from(timestamp),
                        Timestamp.from(timestamp),
                        "CONFIRMED",
                        null,
                        Timestamp.from(timestamp),
                        Timestamp.from(timestamp)));
    }

    @Test
    void rejectsStartAtAfterEndAt() {
        Long roomId = transactionTemplate.execute(
                status -> seededRoom().getId());
        Instant startAt = Instant.parse("2027-05-01T11:00:00Z");
        Instant endAt = Instant.parse("2027-05-01T09:00:00Z");

        assertThrows(
                DataAccessException.class,
                () -> jdbcTemplate.update(
                        "INSERT INTO room_booking "
                                + "(room_id, title, start_at, end_at, booking_status, "
                                + "booked_by, created_at, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        roomId,
                        "Invalid inverted range",
                        Timestamp.from(startAt),
                        Timestamp.from(endAt),
                        "CONFIRMED",
                        null,
                        Timestamp.from(endAt),
                        Timestamp.from(endAt)));
    }

    @Test
    void requiresExistingRoomForeignKey() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "INSERT INTO room_booking "
                                + "(room_id, title, start_at, end_at, booking_status, "
                                + "booked_by, created_at, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        2_000_000_000L,
                        "Missing room booking",
                        Instant.parse("2027-06-01T09:00:00Z"),
                        Instant.parse("2027-06-01T10:00:00Z"),
                        "CONFIRMED",
                        null,
                        Instant.parse("2027-06-01T08:00:00Z"),
                        Instant.parse("2027-06-01T08:00:00Z")));
        assertFalse(bookingRepository.findAll().stream()
                .anyMatch(existing -> "Missing room booking".equals(existing.getTitle())));
    }

    @Test
    void beanValidationRejectsMissingRequiredFields() {
        RoomBookingEntity invalid = new RoomBookingEntity();
        invalid.setTitle(" ");
        invalid.setRoom(null);
        invalid.setStartAt(null);
        invalid.setEndAt(null);
        invalid.setStatus(null);

        Set<String> invalidFields = validator.validate(invalid).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());

        assertTrue(invalidFields.containsAll(Set.of(
                "title", "room", "startAt", "endAt", "status")));
    }

    @Test
    void retainsBookingHistoryWhenStatusChanges() {
        BookingFixture fixture = transactionTemplate.execute(status -> {
            RoomBookingEntity booking = newBooking(
                    seededRoom(),
                    "Retained history booking",
                    Instant.parse("2027-07-01T09:00:00Z"),
                    Instant.parse("2027-07-01T10:00:00Z"),
                    RoomBookingStatus.CONFIRMED,
                    null);
            bookingRepository.saveAndFlush(booking);
            return new BookingFixture(booking.getId(), booking.getRoom().getId());
        });

        try {
            transactionTemplate.executeWithoutResult(status -> {
                RoomBookingEntity booking =
                        bookingRepository.findById(fixture.bookingId()).orElseThrow();
                booking.setStatus(RoomBookingStatus.CANCELLED);
                bookingRepository.saveAndFlush(booking);
            });

            transactionTemplate.executeWithoutResult(status -> {
                List<RoomBookingEntity> history =
                        bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(
                                fixture.roomId());
                assertTrue(history.stream()
                        .anyMatch(booking -> booking.getId().equals(fixture.bookingId())
                                && booking.getStatus() == RoomBookingStatus.CANCELLED));
            });
        } finally {
            deleteBooking(fixture.bookingId());
        }
    }

    @Test
    void roomDeletionDoesNotCascadeBookingRows() {
        RoomFixture roomFixture = transactionTemplate.execute(status -> {
            LabEntity room = newLab("Booking deletion guard lab");
            RoomBookingEntity booking = newBooking(
                    room,
                    "Preserved deletion-history booking",
                    Instant.parse("2027-08-01T09:00:00Z"),
                    Instant.parse("2027-08-01T10:00:00Z"),
                    RoomBookingStatus.CONFIRMED,
                    null);
            bookingRepository.saveAndFlush(booking);
            return new RoomFixture(room.getId(), booking.getId());
        });

        assertThrows(
                DataIntegrityViolationException.class,
                () -> transactionTemplate.execute(status -> {
                    RoomEntity room =
                            roomRepository.findById(roomFixture.roomId()).orElseThrow();
                    roomRepository.delete(room);
                    roomRepository.flush();
                    return null;
                }));

        transactionTemplate.executeWithoutResult(status -> {
            assertTrue(roomRepository.findById(roomFixture.roomId()).isPresent());
            assertTrue(bookingRepository.findById(roomFixture.bookingId()).isPresent());
            assertTrue(bookingRepository.existsByRoom_Id(roomFixture.roomId()));
        });

        deleteBooking(roomFixture.bookingId());
        transactionTemplate.executeWithoutResult(status -> {
            roomRepository.deleteById(roomFixture.roomId());
            roomRepository.flush();
        });
    }

    @Test
    void repositoryQueriesReturnRoomHistory() {
        RoomFixture roomFixture = transactionTemplate.execute(status -> {
            LabEntity room = newLab("Booking history repository lab");
            RoomBookingEntity confirmed = newBooking(
                    room,
                    "Confirmed history booking",
                    Instant.parse("2027-09-01T09:00:00Z"),
                    Instant.parse("2027-09-01T10:00:00Z"),
                    RoomBookingStatus.CONFIRMED,
                    null);
            RoomBookingEntity cancelled = newBooking(
                    room,
                    "Cancelled history booking",
                    Instant.parse("2027-09-01T11:00:00Z"),
                    Instant.parse("2027-09-01T12:00:00Z"),
                    RoomBookingStatus.CANCELLED,
                    null);
            bookingRepository.saveAndFlush(confirmed);
            bookingRepository.saveAndFlush(cancelled);
            return new RoomFixture(
                    room.getId(),
                    confirmed.getId(),
                    cancelled.getId());
        });

        try {
            List<RoomBookingEntity> history =
                    bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(
                            roomFixture.roomId());
            assertEquals(2, history.size());
            assertEquals(
                    List.of(RoomBookingStatus.CONFIRMED, RoomBookingStatus.CANCELLED),
                    history.stream().map(RoomBookingEntity::getStatus).toList());
            assertEquals(
                    1,
                    bookingRepository.findAllByRoom_IdAndStatusOrderByStartAtAscIdAsc(
                                    roomFixture.roomId(), RoomBookingStatus.CONFIRMED)
                            .size());
            assertTrue(bookingRepository.existsByRoom_Id(roomFixture.roomId()));
        } finally {
            deleteBookings(List.of(roomFixture.confirmedBookingId(), roomFixture.cancelledBookingId()));
            transactionTemplate.executeWithoutResult(status -> {
                roomRepository.deleteById(roomFixture.roomId());
                roomRepository.flush();
            });
        }
    }

    @Test
    void databaseConstraintMetadataExists() {
        Integer checkConstraintCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE constraint_schema = DATABASE() "
                        + "AND table_name = 'room_booking' "
                        + "AND constraint_name = 'ck_room_booking_time_range'",
                Integer.class);
        Integer foreignKeyCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.referential_constraints "
                        + "WHERE constraint_schema = DATABASE() "
                        + "AND table_name = 'room_booking' "
                        + "AND constraint_name = 'fk_room_booking_room'",
                Integer.class);
        Integer roomStatusTimeIndexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'room_booking' "
                        + "AND index_name = 'idx_room_booking_room_status_time'",
                Integer.class);
        Integer statusStartIndexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name = 'room_booking' "
                        + "AND index_name = 'idx_room_booking_status_start'",
                Integer.class);

        assertEquals(1, checkConstraintCount);
        assertEquals(1, foreignKeyCount);
        assertEquals(1, roomStatusTimeIndexCount);
        assertEquals(1, statusStartIndexCount);
    }

    private RoomEntity seededRoom() {
        return roomRepository.findByRoomNo(106).orElseThrow();
    }

    private RoomBookingEntity newBooking(
            RoomEntity room,
            String title,
            Instant startAt,
            Instant endAt,
            RoomBookingStatus status,
            String bookedBy) {
        RoomBookingEntity booking = new RoomBookingEntity();
        booking.setRoom(room);
        booking.setTitle(title);
        booking.setStartAt(startAt);
        booking.setEndAt(endAt);
        booking.setStatus(status);
        booking.setBookedBy(bookedBy);
        return booking;
    }

    private LabEntity newLab(String name) {
        LabEntity lab = new LabEntity();
        lab.setRoomNo(uniqueRoomNumber());
        lab.setLabName(name);
        lab.setCapacityOfStudents(10);
        lab.setFloor(seededLab().getFloor());
        return roomRepository.saveAndFlush(lab);
    }

    private LabEntity seededLab() {
        return (LabEntity) roomRepository.findByRoomNo(106).orElseThrow();
    }

    private void deleteBooking(Long bookingId) {
        deleteBookings(List.of(bookingId));
    }

    private void deleteBookings(List<Long> bookingIds) {
        transactionTemplate.executeWithoutResult(status -> {
            for (Long bookingId : bookingIds) {
                bookingRepository.deleteById(bookingId);
            }
            bookingRepository.flush();
        });
    }

    private static int uniqueRoomNumber() {
        return 930_000 + (int) (Math.random() * 60_000);
    }

    private record BookingFixture(Long bookingId, Long roomId) {
    }

    private record RoomFixture(
            Long roomId,
            Long bookingId,
            Long confirmedBookingId,
            Long cancelledBookingId) {

        private RoomFixture(Long roomId, Long bookingId) {
            this(roomId, bookingId, null, null);
        }

        private RoomFixture(Long roomId, Long confirmedBookingId, Long cancelledBookingId) {
            this(roomId, null, confirmedBookingId, cancelledBookingId);
        }
    }
}
