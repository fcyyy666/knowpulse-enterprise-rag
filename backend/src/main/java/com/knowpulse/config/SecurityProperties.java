package com.knowpulse.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "knowpulse.security")
public class SecurityProperties {
    private boolean captchaEnabled = true;
    private int captchaTtlSeconds = 120;
    private int maxLoginFailures = 5;
    private int lockoutMinutes = 15;
    private String adminInviteCode = "KP-ADMIN-2026";
}
