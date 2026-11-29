package com.pclabel.auth;

import com.pclabel.user.UserVo;

public record LoginResponse(String accessToken, UserVo user) {
}
