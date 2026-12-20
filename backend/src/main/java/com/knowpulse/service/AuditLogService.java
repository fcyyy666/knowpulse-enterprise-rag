package com.knowpulse.service;

import com.knowpulse.entity.SysAuditLog;
import com.knowpulse.mapper.SysAuditLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final SysAuditLogMapper sysAuditLogMapper;

    public void log(Long userId, String username, String module, String action,
                    String targetType, String targetId, String detail,
                    HttpServletRequest request, boolean success) {
        try {
            SysAuditLog record = new SysAuditLog();
            record.setUserId(userId);
            record.setUsername(truncate(username, 64));
            record.setModule(truncate(module, 32));
            record.setAction(truncate(action, 64));
            record.setTargetType(truncate(targetType, 32));
            record.setTargetId(truncate(targetId, 64));
            record.setDetail(truncate(detail, 500));
            record.setIp(extractIp(request));
            record.setSuccess(success ? 1 : 0);
            sysAuditLogMapper.insert(record);
        } catch (Exception ex) {
            log.warn("Failed to write audit log: {}", ex.getMessage());
        }
    }

    public static String extractIp(HttpServletRequest request) {
        if (request == null) {
            return "internal";
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            int comma = xff.indexOf(',');
            return truncate(comma > 0 ? xff.substring(0, comma).trim() : xff.trim(), 64);
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return truncate(realIp.trim(), 64);
        }
        return truncate(request.getRemoteAddr(), 64);
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
