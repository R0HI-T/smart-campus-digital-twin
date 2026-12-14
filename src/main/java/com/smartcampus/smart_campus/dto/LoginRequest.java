package com.smartcampus.smart_campus.dto;

import com.smartcampus.smart_campus.entity.UserAccountEntity;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 128) String password) {

    public LoginRequest {
        email = UserAccountEntity.normalizeEmail(email);
    }
}
