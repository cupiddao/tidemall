package com.tidemall.identity.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 邀请关系：每个用户拥有唯一邀请码，注册时可绑定上级（邀请人）。
 */
public interface ReferralApi {

    ReferralView referral(UUID userId);

    record ReferralView(String inviteCode, long invitedCount, List<InviteeView> invitees) {
    }

    record InviteeView(String displayName, Instant invitedAt) {
    }
}
