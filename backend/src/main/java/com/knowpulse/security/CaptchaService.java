package com.knowpulse.security;

import com.knowpulse.config.SecurityProperties;
import com.knowpulse.dto.CaptchaVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CaptchaService {

    private static final String REDIS_KEY_PREFIX = "kp:auth:captcha:";
    private static final String CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz";
    private static final int WIDTH = 120;
    private static final int HEIGHT = 42;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate stringRedisTemplate;
    private final SecurityProperties securityProperties;

    public CaptchaVO generate() {
        String code = randomCode(4);
        String key = UUID.randomUUID().toString().replace("-", "");
        int ttlSeconds = Math.max(30, securityProperties.getCaptchaTtlSeconds());
        stringRedisTemplate.opsForValue().set(
                REDIS_KEY_PREFIX + key,
                code.toLowerCase(Locale.ROOT),
                Duration.ofSeconds(ttlSeconds)
        );
        String base64 = renderPngBase64(code);
        return new CaptchaVO(key, "data:image/png;base64," + base64, ttlSeconds);
    }

    public boolean verifyAndConsume(String key, String inputCode) {
        if (!securityProperties.isCaptchaEnabled()) {
            return true;
        }
        if (!StringUtils.hasText(key) || !StringUtils.hasText(inputCode)) {
            return false;
        }
        String redisKey = REDIS_KEY_PREFIX + key.trim();
        String expected = stringRedisTemplate.opsForValue().get(redisKey);
        // 无论校验是否通过，均立即消费以防重放
        stringRedisTemplate.delete(redisKey);
        if (!StringUtils.hasText(expected)) {
            return false;
        }
        return expected.equalsIgnoreCase(inputCode.trim());
    }

    private String randomCode(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
        }
        return sb.toString();
    }

    private String renderPngBase64(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(245, 248, 255));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 干扰线
            for (int i = 0; i < 6; i++) {
                g.setColor(new Color(180 + RANDOM.nextInt(55), 195 + RANDOM.nextInt(50), 220 + RANDOM.nextInt(35)));
                int x1 = RANDOM.nextInt(WIDTH);
                int y1 = RANDOM.nextInt(HEIGHT);
                int x2 = RANDOM.nextInt(WIDTH);
                int y2 = RANDOM.nextInt(HEIGHT);
                g.drawLine(x1, y1, x2, y2);
            }

            // 噪点
            for (int i = 0; i < 40; i++) {
                g.setColor(new Color(150 + RANDOM.nextInt(80), 160 + RANDOM.nextInt(80), 180 + RANDOM.nextInt(70)));
                g.fillRect(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT), 1, 1);
            }

            // 验证码字符
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
            for (int i = 0; i < code.length(); i++) {
                g.setColor(new Color(25 + RANDOM.nextInt(75), 60 + RANDOM.nextInt(80), 150 + RANDOM.nextInt(90)));
                int x = 16 + i * 24 + RANDOM.nextInt(4);
                int y = 29 + RANDOM.nextInt(5) - 2;
                double angle = (RANDOM.nextDouble() - 0.5) * 0.35;
                g.rotate(angle, x, y);
                g.drawString(String.valueOf(code.charAt(i)), x, y);
                g.rotate(-angle, x, y);
            }
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", baos);
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to render captcha image", ex);
        }
    }
}
