package com.tidemall.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;
import java.util.UUID;

/**
 * 支付密码：站内消费（积分兑换等）的二次确认凭证，6 位数字，独立于登录密码。
 */
public interface PaymentPasswordApi {

    StatusView status(UUID userId);

    void set(UUID userId, SetCommand command);

    void change(UUID userId, ChangeCommand command);

    /**
     * 校验支付密码；未设置 / 锁定 / 错误都会抛出对应 {@link AuthErrorCode}。
     */
    void verify(UUID userId, String password);

    record StatusView(boolean set, boolean locked, Instant lockedUntil) {
    }

    record SetCommand(
            @NotBlank @Pattern(regexp = "^\\d{6}$", message = "支付密码需为 6 位数字") String password) {
    }

    record ChangeCommand(
            @NotBlank @Pattern(regexp = "^\\d{6}$", message = "支付密码需为 6 位数字") String oldPassword,
            @NotBlank @Pattern(regexp = "^\\d{6}$", message = "支付密码需为 6 位数字") String newPassword) {
    }
}
