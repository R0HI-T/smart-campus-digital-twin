package com.smartcampus.smart_campus.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record EquipmentAllocationRequest(
        @NotNull @Positive Long labId) {
}
