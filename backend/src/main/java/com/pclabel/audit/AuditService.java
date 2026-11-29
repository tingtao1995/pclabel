package com.pclabel.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.common.SecurityUtils;
import com.pclabel.user.SysUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {
    private final SysAuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    public void log(String action, String targetType, String targetId, Object detail) {
        SysUser user = SecurityUtils.currentUserOrNull();
        logAs(user == null ? null : user.getId(), action, targetType, targetId, detail);
    }

    public void logAs(String userId, String action, String targetType, String targetId, Object detail) {
        try {
            SysAuditLog entry = new SysAuditLog();
            entry.setUserId(userId);
            entry.setAction(action);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId);
            if (detail != null) {
                entry.setDetail(objectMapper.writeValueAsString(detail));
            }
            entry.setIp(currentIp());
            mapper.insert(entry);
        } catch (Exception e) {
            log.warn("Failed to write audit log: {}", e.getMessage());
        }
    }

    private String currentIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            return forwarded != null ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
        }
        return null;
    }
}
