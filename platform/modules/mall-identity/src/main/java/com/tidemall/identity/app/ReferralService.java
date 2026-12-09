package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.ReferralApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.InviteCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ReferralService implements ReferralApi {

    private final AppUserRepository users;
    private final AuthProperties authProperties;

    public ReferralService(AppUserRepository users, AuthProperties authProperties) {
        this.users = users;
        this.authProperties = authProperties;
    }

    /**
     * 创建用户时绑定上级。邀请码为空表示自然注册；无效邀请码直接拒绝注册。
     */
    public void attachOnCreate(AppUser user, String inviteCode) {
        String code = InviteCodes.normalize(inviteCode);
        if (code == null || code.isBlank()) {
            return;
        }
        // 首次部署的全局邀请码：允许注册但不绑定上级
        String initialCode = InviteCodes.normalize(authProperties.getInitialInviteCode());
        if (initialCode != null && !initialCode.isBlank() && initialCode.equals(code)) {
            return;
        }
        AppUser referrer = users.findByInviteCode(code)
                .orElseThrow(() -> new BizException(AuthErrorCode.INVITE_CODE_INVALID, "邀请码无效"));
        if (referrer.getId().equals(user.getId())) {
            throw new BizException(AuthErrorCode.INVITE_CODE_INVALID, "不能使用自己的邀请码");
        }
        user.bindReferrer(referrer.getId(), Instant.now());
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> teamMemberIds(UUID userId) {
        if (userId == null) {
            return List.of();
        }
        return users.findTeamMemberIds(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public ReferralView referral(UUID userId) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found"));
        long invited = users.countByReferrerId(userId);
        List<InviteeView> invitees = users.findTop50ByReferrerIdOrderByInvitedAtDesc(userId).stream()
                .map(invitee -> new InviteeView(displayName(invitee), invitee.getInvitedAt()))
                .toList();
        return new ReferralView(user.getInviteCode(), invited, invitees);
    }

    private static String displayName(AppUser user) {
        if (user.getNickname() != null && !user.getNickname().isBlank()) {
            return user.getNickname();
        }
        return "用户 " + user.getInviteCode().substring(0, 4);
    }
}
