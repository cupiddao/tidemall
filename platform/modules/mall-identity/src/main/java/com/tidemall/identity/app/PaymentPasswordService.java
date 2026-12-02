package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.identity.domain.PaymentPassword;
import com.tidemall.identity.domain.PaymentPasswordRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class PaymentPasswordService implements PaymentPasswordApi {

    private final PaymentPasswordRepository passwords;
    private final PasswordHasher hasher;

    public PaymentPasswordService(PaymentPasswordRepository passwords, PasswordHasher hasher) {
        this.passwords = passwords;
        this.hasher = hasher;
    }

    @Override
    @Transactional(readOnly = true)
    public StatusView status(UUID userId) {
        requireUser(userId);
        return passwords.findById(userId)
                .map(row -> new StatusView(true, row.isLocked(Instant.now()), row.getLockedUntil()))
                .orElseGet(() -> new StatusView(false, false, null));
    }

    @Override
    @Transactional
    public void set(UUID userId, SetCommand command) {
        requireUser(userId);
        if (passwords.findById(userId).isPresent()) {
            throw new BizException(AuthErrorCode.PAYMENT_PASSWORD_ALREADY_SET,
                    "支付密码已设置，请使用修改功能");
        }
        try {
            passwords.save(PaymentPassword.create(userId, hasher.hash(command.password())));
        } catch (DataIntegrityViolationException ex) {
            // 并发首次设置：唯一主键兜底
            throw new BizException(AuthErrorCode.PAYMENT_PASSWORD_ALREADY_SET,
                    "支付密码已设置，请使用修改功能");
        }
    }

    @Override
    @Transactional
    public void change(UUID userId, ChangeCommand command) {
        requireUser(userId);
        Instant now = Instant.now();
        PaymentPassword row = passwords.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.PAYMENT_PASSWORD_NOT_SET,
                        "请先设置支付密码"));
        if (row.isLocked(now)) {
            throw new BizException(AuthErrorCode.PAYMENT_PASSWORD_LOCKED,
                    "支付密码错误次数过多，请 15 分钟后再试");
        }
        if (!hasher.matches(command.oldPassword(), row.getPasswordHash())) {
            row.recordFailure(now);
            passwords.save(row);
            throw new BizException(AuthErrorCode.INVALID_PAYMENT_PASSWORD, "原支付密码错误");
        }
        row.replaceHash(hasher.hash(command.newPassword()));
        passwords.save(row);
    }

    /**
     * 独立事务：积分兑换失败回滚时，密码错误次数不能被一起回滚，否则可以绕过锁定。
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = BizException.class)
    public void verify(UUID userId, String password) {
        requireUser(userId);
        if (password == null || !password.matches("^\\d{6}$")) {
            throw new BizException(AuthErrorCode.INVALID_PAYMENT_PASSWORD, "请输入 6 位数字支付密码");
        }
        Instant now = Instant.now();
        PaymentPassword row = passwords.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.PAYMENT_PASSWORD_NOT_SET,
                        "请先设置支付密码"));
        if (row.isLocked(now)) {
            throw new BizException(AuthErrorCode.PAYMENT_PASSWORD_LOCKED,
                    "支付密码错误次数过多，请 15 分钟后再试");
        }
        if (!hasher.matches(password, row.getPasswordHash())) {
            row.recordFailure(now);
            passwords.save(row);
            throw new BizException(AuthErrorCode.INVALID_PAYMENT_PASSWORD, "支付密码错误");
        }
        row.recordSuccess();
        passwords.save(row);
    }

    private static void requireUser(UUID userId) {
        if (userId == null) {
            throw new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found");
        }
    }
}
