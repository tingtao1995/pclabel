package com.pclabel.auth;

import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.common.ErrorCode;
import com.pclabel.common.R;
import com.pclabel.common.SecurityUtils;
import com.pclabel.user.SysUser;
import com.pclabel.user.SysUserMapper;
import com.pclabel.user.UserVo;
import com.pclabel.user.UserService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final String REFRESH_COOKIE = "refresh_token";

    private final UserService userService;
    private final SysUserMapper userMapper;
    private final JwtService jwtService;
    private final AuditService auditService;

    @PostMapping("/login")
    public R<LoginResponse> login(@Valid @RequestBody LoginRequest req, HttpServletResponse response) {
        SysUser user = userService.authenticate(req.username(), req.password());
        String access = jwtService.createAccessToken(user);
        String refresh = jwtService.createRefreshToken(user);
        writeRefreshCookie(response, refresh);
        auditService.logAs(user.getId(), "LOGIN", "USER", user.getId(), null);
        return R.ok(new LoginResponse(access, UserVo.from(user)));
    }

    @PostMapping("/refresh")
    public R<LoginResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                    HttpServletResponse response) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }
        Claims claims;
        try {
            claims = jwtService.parse(refreshToken);
        } catch (Exception e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }
        if (!"refresh".equals(claims.get("typ"))) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "无效的刷新令牌");
        }
        SysUser user = userMapper.selectById(claims.getSubject());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号不可用");
        }
        writeRefreshCookie(response, jwtService.createRefreshToken(user));
        return R.ok(new LoginResponse(jwtService.createAccessToken(user), UserVo.from(user)));
    }

    @PostMapping("/logout")
    public R<Void> logout(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true).path("/api/auth").maxAge(0).sameSite("Lax").build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return R.ok();
    }

    @GetMapping("/me")
    public R<UserVo> me() {
        return R.ok(UserVo.from(SecurityUtils.currentUser()));
    }

    private void writeRefreshCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, token)
                .httpOnly(true)
                .secure(false)
                .path("/api/auth")
                .maxAge(Duration.ofSeconds(jwtService.refreshTtlSeconds()))
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
