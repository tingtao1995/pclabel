package com.pclabel.project;

import jakarta.validation.constraints.NotNull;

public record MemberRequest(@NotNull String userId, String projectRole) {
}
