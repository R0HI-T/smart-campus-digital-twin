package com.smartcampus.smart_campus.dto;

import com.smartcampus.smart_campus.entity.RoomBookingStatus;
import java.time.Instant;

public record RoomBookingResponse(
        Long id,
        Long roomId,
        String title,
        Instant startAt,
        Instant endAt,
        RoomBookingStatus status,
        String bookedBy,
        Instant createdAt,
        Instant updatedAt) {
}
