package com.knowpulse;

import com.knowpulse.security.JwtUtil;
import com.knowpulse.security.PasswordUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityUtilTest {

    private static final String TEST_SECRET = "knowpulse-unit-test-secret-key-at-least-32-bytes-long";

    @Test
    void jwtRoundTripAndClaimsMatch() {
        JwtUtil jwtUtil = new JwtUtil(TEST_SECRET, 2);
        String token = jwtUtil.generateToken(42L, "admin", "ADMIN");

        Claims claims = jwtUtil.parseToken(token);
        assertNotNull(claims.getId());
        assertTrue(jwtUtil.getRemainingSeconds(claims) > 0);
        assertEquals("42", claims.getSubject());
        assertEquals("admin", claims.get("username", String.class));
        assertEquals("ADMIN", claims.get("role", String.class));
    }

    @Test
    void jwtRejectsTamperedToken() {
        JwtUtil jwtUtil = new JwtUtil(TEST_SECRET, 2);
        String token = jwtUtil.generateToken(1L, "employee", "USER");
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThrows(JwtException.class, () -> jwtUtil.parseToken(tampered));
    }

    @Test
    void jwtRejectsShortSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("too-short", 1));
    }

    @Test
    void bcryptEncodesAndMatchesCorrectly() {
        String raw = "admin123";
        String encoded = PasswordUtil.encode(raw);

        assertNotEquals(raw, encoded);
        assertTrue(PasswordUtil.matches(raw, encoded));
        assertFalse(PasswordUtil.matches("wrong-password", encoded));
    }
}
