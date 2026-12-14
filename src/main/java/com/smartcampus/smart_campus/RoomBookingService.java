package com.smartcampus.smart_campus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.smartcampus.smart_campus.dto.RoomAvailabilityResponse;
import com.smartcampus.smart_campus.dto.RoomBookingRequest;
import com.smartcampus.smart_campus.dto.RoomBookingResponse;
import com.smartcampus.smart_campus.entity.RoomBookingEntity;
import com.smartcampus.smart_campus.entity.RoomBookingRepository;
import com.smartcampus.smart_campus.entity.RoomBookingStatus;
import com.smartcampus.smart_campus.entity.RoomEntity;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserRole;
import com.smartcampus.smart_campus.exception.RoomBookingException;
import com.smartcampus.smart_campus.security.CurrentAccountResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomBookingService {

    private final RoomBookingRepository bookingRepository;
    private final RoomRepository roomRepository;
    private final CurrentAccountResolver currentAccountResolver;

    public RoomBookingService(
            RoomBookingRepository bookingRepository,
            RoomRepository roomRepository,
            CurrentAccountResolver currentAccountResolver) {
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
        this.currentAccountResolver = currentAccountResolver;
    }

    @Transactional
    public RoomBookingResponse createBooking(RoomBookingRequest request) {
        UserAccountEntity account = currentAccountResolver.requireCurrentAccount();
        if (!request.startAt().isBefore(request.endAt())) {
            throw new RoomBookingException(
                    RoomBookingException.Code.INVALID_TIME_RANGE,
                    "Booking startAt must be before endAt.");
        }

        RoomEntity room = roomRepository.findByIdForUpdate(request.roomId())
                .orElseThrow(() -> new RoomBookingException(
                        RoomBookingException.Code.ROOM_NOT_FOUND,
                        "Room " + request.roomId() + " was not found."));

        boolean overlaps = bookingRepository
                .existsByRoom_IdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
                        room.getId(),
                        RoomBookingStatus.CONFIRMED,
                        request.endAt(),
                        request.startAt());
        if (overlaps) {
            throw new RoomBookingException(
                    RoomBookingException.Code.BOOKING_CONFLICT,
                    "The room is already booked during the requested time.");
        }

        RoomBookingEntity booking = new RoomBookingEntity();
        booking.setRoom(room);
        booking.setTitle(request.title());
        booking.setStartAt(request.startAt());
        booking.setEndAt(request.endAt());
        booking.setStatus(RoomBookingStatus.CONFIRMED);
        booking.setOwner(account);
        booking.setBookedBy(account.getDisplayName());
        return toResponse(bookingRepository.saveAndFlush(booking));
    }

    @Transactional(readOnly = true)
    public RoomBookingResponse getBooking(Long bookingId) {
        UserAccountEntity account = currentAccountResolver.requireCurrentAccount();
        return toResponse(findBooking(bookingId, account));
    }

    @Transactional(readOnly = true)
    public List<RoomBookingResponse> getRoomBookings(
            Long roomId,
            Instant from,
            Instant to) {
        validateOptionalRange(from, to);
        if (!roomRepository.existsById(roomId)) {
            throw roomNotFound(roomId);
        }

        UserAccountEntity account = currentAccountResolver.requireCurrentAccount();
        List<RoomBookingEntity> bookings = from == null
                ? (isAdmin(account)
                        ? bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(roomId)
                        : bookingRepository.findAllByRoom_IdAndOwner_IdOrderByStartAtAscIdAsc(
                                roomId, account.getId()))
                : (isAdmin(account)
                        ? bookingRepository
                                .findAllByRoom_IdAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAscIdAsc(
                                        roomId, to, from)
                        : bookingRepository
                                .findAllByRoom_IdAndOwner_IdAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAscIdAsc(
                                        roomId, account.getId(), to, from));
        return bookings.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RoomAvailabilityResponse checkAvailability(
            Long roomId,
            Instant startAt,
            Instant endAt) {
        validateRange(startAt, endAt);
        if (!roomRepository.existsById(roomId)) {
            throw roomNotFound(roomId);
        }

        boolean available = !bookingRepository
                .existsByRoom_IdAndStatusAndStartAtLessThanAndEndAtGreaterThan(
                        roomId,
                        RoomBookingStatus.CONFIRMED,
                        endAt,
                        startAt);
        return new RoomAvailabilityResponse(roomId, startAt, endAt, available);
    }

    @Transactional
    public RoomBookingResponse cancelBooking(Long bookingId) {
        UserAccountEntity account = currentAccountResolver.requireCurrentAccount();
        RoomBookingEntity booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(this::bookingNotFound);
        requireOwnerOrAdmin(booking, account);
        if (booking.getStatus() != RoomBookingStatus.CANCELLED) {
            booking.setStatus(RoomBookingStatus.CANCELLED);
            booking = bookingRepository.saveAndFlush(booking);
        }
        return toResponse(booking);
    }

    @Transactional
    public RoomBookingResponse rescheduleBooking(
            Long bookingId,
            RoomBookingRequest request) {
        UserAccountEntity account = currentAccountResolver.requireCurrentAccount();
        validateRange(request.startAt(), request.endAt());

        Long observedRoomId = (isAdmin(account)
                ? bookingRepository.findRoomIdById(bookingId)
                : bookingRepository.findRoomIdByIdAndOwner_Id(bookingId, account.getId()))
                .orElseThrow(this::bookingNotFound);
        List<Long> lockedRoomIds = new ArrayList<>(2);
        lockedRoomIds.add(observedRoomId);
        if (!observedRoomId.equals(request.roomId())) {
            lockedRoomIds.add(request.roomId());
        }
        lockedRoomIds.sort(Long::compareTo);

        RoomEntity destination = null;
        for (Long roomId : lockedRoomIds) {
            RoomEntity lockedRoom = roomRepository.findByIdForUpdate(roomId)
                    .orElseThrow(() -> roomNotFound(roomId));
            if (roomId.equals(request.roomId())) {
                destination = lockedRoom;
            }
        }
        if (destination == null) {
            throw roomNotFound(request.roomId());
        }

        RoomBookingEntity booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(this::bookingNotFound);
        requireOwnerOrAdmin(booking, account);
        if (booking.getStatus() != RoomBookingStatus.CONFIRMED) {
            throw new RoomBookingException(
                    RoomBookingException.Code.BOOKING_NOT_RESCHEDULABLE,
                    "Only confirmed bookings can be rescheduled.");
        }
        if (!lockedRoomIds.contains(booking.getRoom().getId())) {
            throw new RoomBookingException(
                    RoomBookingException.Code.BOOKING_CHANGED_DURING_RESCHEDULE,
                    "The booking's room changed during rescheduling. Retry the request.");
        }

        boolean overlaps = bookingRepository
                .findFirstByRoom_IdAndStatusAndStartAtLessThanAndEndAtGreaterThanAndIdNotOrderByIdAsc(
                        request.roomId(),
                        RoomBookingStatus.CONFIRMED,
                        request.endAt(),
                        request.startAt(),
                        bookingId)
                .isPresent();
        if (overlaps) {
            throw new RoomBookingException(
                    RoomBookingException.Code.BOOKING_CONFLICT,
                    "The room is already booked during the requested time.");
        }

        booking.setRoom(destination);
        booking.setTitle(request.title());
        booking.setStartAt(request.startAt());
        booking.setEndAt(request.endAt());
        return toResponse(bookingRepository.saveAndFlush(booking));
    }

    private RoomBookingEntity findBooking(Long bookingId, UserAccountEntity account) {
        return (isAdmin(account)
                ? bookingRepository.findById(bookingId)
                : bookingRepository.findByIdAndOwner_Id(bookingId, account.getId()))
                .orElseThrow(this::bookingNotFound);
    }

    private boolean isAdmin(UserAccountEntity account) {
        return account.getRole() == UserRole.ADMIN;
    }

    private void requireOwnerOrAdmin(
            RoomBookingEntity booking,
            UserAccountEntity account) {
        if (!isAdmin(account)
                && (booking.getOwner() == null
                        || !booking.getOwner().getId().equals(account.getId()))) {
            throw bookingNotFound();
        }
    }

    private void validateOptionalRange(Instant from, Instant to) {
        if ((from == null) != (to == null)) {
            throw new RoomBookingException(
                    RoomBookingException.Code.INVALID_TIME_RANGE,
                    "Both from and to timestamps must be supplied together.");
        }
        if (from != null) {
            validateRange(from, to);
        }
    }

    private void validateRange(Instant startAt, Instant endAt) {
        if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
            throw new RoomBookingException(
                    RoomBookingException.Code.INVALID_TIME_RANGE,
                    "The start timestamp must be before the end timestamp.");
        }
    }

    private RoomBookingException roomNotFound(Long roomId) {
        return new RoomBookingException(
                RoomBookingException.Code.ROOM_NOT_FOUND,
                "Room " + roomId + " was not found.");
    }

    private RoomBookingException bookingNotFound() {
        return new RoomBookingException(
                RoomBookingException.Code.BOOKING_NOT_FOUND,
                "The requested booking was not found.");
    }

    private RoomBookingResponse toResponse(RoomBookingEntity booking) {
        return new RoomBookingResponse(
                booking.getId(),
                booking.getRoom().getId(),
                booking.getTitle(),
                booking.getStartAt(),
                booking.getEndAt(),
                booking.getStatus(),
                booking.getBookedBy(),
                booking.getCreatedAt(),
                booking.getUpdatedAt());
    }
}
