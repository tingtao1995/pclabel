package com.pclabel.user;

public record UserVo(String id, String username, String nickname, String email,
                     String systemRole, Boolean enabled, String createdAt) {
    public static UserVo from(SysUser u) {
        return new UserVo(u.getId(), u.getUsername(), u.getNickname(), u.getEmail(),
                u.getSystemRole(), u.getEnabled(), u.getCreatedAt());
    }
}
