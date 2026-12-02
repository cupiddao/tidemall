package com.tidemall.identity.app;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * BCrypt 密码哈希。强度 10 在移动端登录与后台登录场景下兼顾安全与延迟（本地约 60–80ms）。
 */
@Component
public class PasswordHasher {

    private static final int STRENGTH = 10;
    private static final String DUMMY_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoO5a1s0P1Y9m9o8mJ5b9Z8p8m5o5a9K1u";

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(STRENGTH);

    public String hash(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String passwordHash) {
        return encoder.matches(rawPassword, passwordHash);
    }

    /**
     * 账号不存在时也执行一次等价的 BCrypt 校验，避免通过响应时间枚举已注册账号。
     */
    public void burnTime(String rawPassword) {
        encoder.matches(rawPassword, DUMMY_HASH);
    }
}
