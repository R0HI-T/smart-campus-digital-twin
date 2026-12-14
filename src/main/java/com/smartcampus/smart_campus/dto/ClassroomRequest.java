package com.smartcampus.smart_campus.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.groups.Default;
import com.smartcampus.smart_campus.entity.RoomType;

public record ClassroomRequest(
        @NotNull(groups = {Create.class, Update.class})
        @Positive(groups = {Default.class, Create.class, Update.class}) Integer roomNo,
        @NotNull @Positive Integer capacity,
        @NotBlank @Size(max = 50) String className,
        @NotBlank @Pattern(regexp = "(?i)black board|white board|smart board") String teachingBoard,
        @NotNull @Min(0) Integer lights,
        @NotNull @Min(0) Integer fans,
        @NotNull @Min(0) Integer doors,
        @NotNull @Min(0) Integer windows,
        @NotNull @Min(0) Integer cctvs,
        @NotNull Boolean projector,
        @Positive(groups = Create.class) Long floorId,
        RoomType roomType) {

    public interface Create extends Default {
    }

    public interface Update extends Default {
    }
}
