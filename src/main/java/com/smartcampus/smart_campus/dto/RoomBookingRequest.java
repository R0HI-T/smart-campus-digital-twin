package com.smartcampus.smart_campus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record RoomBookingRequest(
        @NotNull @Positive Long roomId,
        @NotBlank @Size(max = 120) String title,
        @NotNull Instant startAt,
        @NotNull Instant endAt,
        @Size(max = 100) String bookedBy) {
}
