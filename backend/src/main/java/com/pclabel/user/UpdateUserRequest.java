package com.pclabel.user;

public record UpdateUserRequest(
        String nickname,
        String email,
        String systemRole,
        Boolean enabled,
        String password) {
}
