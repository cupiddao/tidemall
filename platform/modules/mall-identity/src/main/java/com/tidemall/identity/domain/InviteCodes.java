package com.tidemall.identity.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.UUID;

/**
 * 邀请码由用户 ID 确定性派生（10 位大写十六进制），无需额外的发号表；
 * 迁移脚本对存量用户使用同一算法回填。
 */
public final class InviteCodes {

    private static final int LENGTH = 10;

    private InviteCodes() {
    }

    public static String of(UUID userId) {
        return md5Hex(userId.toString()).substring(0, LENGTH).toUpperCase(Locale.ROOT);
    }

    /** 用户输入的邀请码统一去空格、转大写。 */
    public static String normalize(String raw) {
        return raw == null ? null : raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String md5Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16));
                builder.append(Character.forDigit(b & 0xF, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("MD5 unavailable", ex);
        }
    }
}
