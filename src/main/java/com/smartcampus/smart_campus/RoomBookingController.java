package com.smartcampus.smart_campus;

import java.time.Instant;
import java.util.List;
import com.smartcampus.smart_campus.dto.RoomAvailabilityResponse;
import com.smartcampus.smart_campus.dto.RoomBookingRequest;
import com.smartcampus.smart_campus.dto.RoomBookingResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RoomBookingController {

    private final RoomBookingService bookingService;

    public RoomBookingController(RoomBookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/api/bookings")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public ResponseEntity<RoomBookingResponse> createBooking(
            @Valid @RequestBody RoomBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bookingService.createBooking(request));
    }

    @GetMapping("/api/bookings/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public RoomBookingResponse getBooking(@PathVariable Long id) {
        return bookingService.getBooking(id);
    }

    @PostMapping("/api/bookings/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public RoomBookingResponse cancelBooking(@PathVariable Long id) {
        return bookingService.cancelBooking(id);
    }

    @PutMapping("/api/bookings/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public RoomBookingResponse rescheduleBooking(
            @PathVariable Long id,
            @Valid @RequestBody RoomBookingRequest request) {
        return bookingService.rescheduleBooking(id, request);
    }

    @GetMapping("/api/rooms/{roomId}/bookings")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public List<RoomBookingResponse> getRoomBookings(
            @PathVariable Long roomId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return bookingService.getRoomBookings(roomId, from, to);
    }

    @GetMapping("/api/rooms/{roomId}/availability")
    @PreAuthorize("hasAnyRole('ADMIN', 'FACULTY', 'STUDENT')")
    public RoomAvailabilityResponse checkAvailability(
            @PathVariable Long roomId,
            @RequestParam Instant startAt,
            @RequestParam Instant endAt) {
        return bookingService.checkAvailability(roomId, startAt, endAt);
    }
}
