package com.pclabel.common;

import com.pclabel.user.SysUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {
    private SecurityUtils() {
    }

    public static SysUser currentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof SysUser user) {
            return user;
        }
        return null;
    }

    public static SysUser currentUser() {
        SysUser user = currentUserOrNull();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return user;
    }

    public static String currentUserId() {
        return currentUser().getId();
    }

    public static boolean isAdmin() {
        SysUser user = currentUserOrNull();
        return user != null && "ADMIN".equals(user.getSystemRole());
    }
}
