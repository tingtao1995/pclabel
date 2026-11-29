package com.pclabel.init;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pclabel.user.SysUser;
import com.pclabel.user.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements ApplicationRunner {
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        Long count = userMapper.selectCount(new LambdaQueryWrapper<>());
        if (count != null && count > 0) {
            return;
        }
        SysUser admin = new SysUser();
        admin.setUsername("admin");
        admin.setPasswordHash(passwordEncoder.encode("admin123"));
        admin.setNickname("系统管理员");
        admin.setSystemRole("ADMIN");
        admin.setEnabled(true);
        userMapper.insert(admin);
        log.warn("Initialized default admin account: admin / admin123 (please change the password)");
    }
}
