package com.smartcampus.smart_campus;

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

    @Transactional
    public RoomBookingResponse cancelBooking(Long bookingId) {
        RoomBookingEntity booking = findBooking(bookingId);
        if (booking.getStatus() != RoomBookingStatus.CANCELLED) {
            booking.setStatus(RoomBookingStatus.CANCELLED);
            booking = bookingRepository.saveAndFlush(booking);
        }
        return toResponse(booking);
    }

    private RoomBookingEntity findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RoomBookingException(
                        RoomBookingException.Code.BOOKING_NOT_FOUND,
                        "Booking " + bookingId + " was not found."));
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
