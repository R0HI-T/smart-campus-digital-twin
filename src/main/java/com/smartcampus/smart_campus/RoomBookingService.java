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
import com.smartcampus.smart_campus.exception.RoomBookingException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomBookingService {

    private final RoomBookingRepository bookingRepository;
    private final RoomRepository roomRepository;

    public RoomBookingService(
            RoomBookingRepository bookingRepository,
            RoomRepository roomRepository) {
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
    }

    @Transactional
    public RoomBookingResponse createBooking(RoomBookingRequest request) {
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
        booking.setBookedBy(request.bookedBy());
        return toResponse(bookingRepository.saveAndFlush(booking));
    }

    @Transactional(readOnly = true)
    public RoomBookingResponse getBooking(Long bookingId) {
        return toResponse(findBooking(bookingId));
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

        List<RoomBookingEntity> bookings = from == null
                ? bookingRepository.findAllByRoom_IdOrderByStartAtAscIdAsc(roomId)
                : bookingRepository
                        .findAllByRoom_IdAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAscIdAsc(
                                roomId, to, from);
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
        RoomBookingEntity booking = findBooking(bookingId);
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
        validateRange(request.startAt(), request.endAt());

        Long observedRoomId = bookingRepository.findRoomIdById(bookingId)
                .orElseThrow(() -> bookingNotFound(bookingId));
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
                .orElseThrow(() -> bookingNotFound(bookingId));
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
        booking.setBookedBy(request.bookedBy());
        return toResponse(bookingRepository.saveAndFlush(booking));
    }

    private RoomBookingEntity findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> bookingNotFound(bookingId));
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

    private RoomBookingException bookingNotFound(Long bookingId) {
        return new RoomBookingException(
                RoomBookingException.Code.BOOKING_NOT_FOUND,
                "Booking " + bookingId + " was not found.");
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
