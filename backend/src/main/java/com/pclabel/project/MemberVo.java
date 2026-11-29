package com.pclabel.project;

public record MemberVo(String userId, String username, String nickname, String systemRole,
                       String projectRole, String createdAt) {
}
