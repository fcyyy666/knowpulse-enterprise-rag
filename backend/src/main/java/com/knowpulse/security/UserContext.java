package com.knowpulse.security;

import lombok.AllArgsConstructor;
import lombok.Data;

public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long getUserId() {
        LoginUser user = HOLDER.get();
        return user == null ? null : user.getUserId();
    }

    public static void clear() {
        HOLDER.remove();
    }

    @Data
    @AllArgsConstructor
    public static class LoginUser {
        private Long userId;
        private String username;
        private String role;
        private String department;
        private String jti;

        public LoginUser(Long userId, String username, String role) {
            this(userId, username, role, null, null);
        }
    }
}
