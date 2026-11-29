package com.pclabel.user;

import jakarta.validation.constraints.NotBlank;

public record CreateUserRequest(
        @NotBlank String username,
        @NotBlank String password,
        String nickname,
        String email,
        String systemRole) {
}
