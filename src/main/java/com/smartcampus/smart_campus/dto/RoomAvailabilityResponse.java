package com.smartcampus.smart_campus.dto;

import java.time.Instant;

public record RoomAvailabilityResponse(
        Long roomId,
        Instant startAt,
        Instant endAt,
        boolean available) {
}
