package com.pclabel.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pclabel.common.BizException;
import com.pclabel.common.ErrorCode;
import com.pclabel.common.PageResult;
import com.pclabel.common.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {
    private final SysUserMapper mapper;
    private final PasswordEncoder passwordEncoder;

    public SysUser authenticate(String username, String password) {
        SysUser user = mapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        return user;
    }

    public SysUser getById(String id) {
        SysUser user = mapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("用户");
        }
        return user;
    }

    public PageResult<UserVo> list(int page, int size, String keyword) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getNickname, keyword));
        }
        wrapper.orderByDesc(SysUser::getCreatedAt).orderByAsc(SysUser::getUsername);
        Page<SysUser> result = mapper.selectPage(new Page<>(Math.max(1, page), Math.min(100, Math.max(1, size))), wrapper);
        return PageResult.of(result.getTotal(), result.getRecords().stream().map(UserVo::from).toList());
    }

    public List<UserVo> options() {
        return mapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getEnabled, true)
                        .orderByAsc(SysUser::getUsername))
                .stream().map(UserVo::from).toList();
    }

    public UserVo create(CreateUserRequest req) {
        if (mapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, req.username())) > 0) {
            throw BizException.conflict("用户名已存在");
        }
        if (req.password() == null || req.password().length() < 6) {
            throw new BizException("密码长度至少 6 位");
        }
        String role = normalizeRole(req.systemRole());
        SysUser user = new SysUser();
        user.setUsername(req.username().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setNickname(StringUtils.hasText(req.nickname()) ? req.nickname() : req.username().trim());
        user.setEmail(req.email());
        user.setSystemRole(role);
        user.setEnabled(true);
        mapper.insert(user);
        return UserVo.from(user);
    }

    public UserVo update(String id, UpdateUserRequest req) {
        SysUser user = getById(id);
        if (StringUtils.hasText(req.nickname())) {
            user.setNickname(req.nickname());
        }
        if (req.email() != null) {
            user.setEmail(req.email());
        }
        if (StringUtils.hasText(req.systemRole())) {
            user.setSystemRole(normalizeRole(req.systemRole()));
        }
        if (req.enabled() != null) {
            if (!req.enabled() && id.equals(SecurityUtils.currentUserId())) {
                throw new BizException("不能禁用当前登录账号");
            }
            user.setEnabled(req.enabled());
        }
        if (StringUtils.hasText(req.password())) {
            if (req.password().length() < 6) {
                throw new BizException("密码长度至少 6 位");
            }
            user.setPasswordHash(passwordEncoder.encode(req.password()));
        }
        mapper.updateById(user);
        return UserVo.from(user);
    }

    public void disable(String id) {
        SysUser user = getById(id);
        if (id.equals(SecurityUtils.currentUserId())) {
            throw new BizException("不能禁用当前登录账号");
        }
        user.setEnabled(false);
        mapper.updateById(user);
    }

    private String normalizeRole(String role) {
        if (!StringUtils.hasText(role)) {
            return "USER";
        }
        String upper = role.trim().toUpperCase();
        if (!upper.equals("ADMIN") && !upper.equals("USER")) {
            throw new BizException("系统角色只能为 ADMIN 或 USER");
        }
        return upper;
    }
}
