package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.InviteCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReferralServiceTest {

    @Mock
    private AppUserRepository users;

    private ReferralService service;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ReferralService(users, new AuthProperties());
    }

    @Test
    void bindsReferrerForValidInviteCode() {
        AppUser referrer = AppUser.create("0x0000000000000000000000000000000000000001");
        when(users.findByInviteCode("ABC123")).thenReturn(Optional.of(referrer));
        AppUser newcomer = AppUser.create("0x0000000000000000000000000000000000000002");

        service.attachOnCreate(newcomer, " abc123 ");

        assertThat(newcomer.getReferrerId()).isEqualTo(referrer.getId());
        assertThat(newcomer.getInvitedAt()).isNotNull();
    }

    @Test
    void initialInviteCodeCreatesRootUserWithoutReferrer() {
        AuthProperties properties = new AuthProperties();
        properties.setInitialInviteCode("INIT2026");
        service = new ReferralService(users, properties);
        AppUser user = AppUser.create("0x0000000000000000000000000000000000000005");

        service.attachOnCreate(user, "init2026");

        assertThat(user.getReferrerId()).isNull();
        verify(users, never()).findByInviteCode(any());
    }

    @Test
    void rejectsUnknownInviteCode() {
        when(users.findByInviteCode("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.attachOnCreate(AppUser.create("0x0000000000000000000000000000000000000003"), "nope"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.INVITE_CODE_INVALID));
    }

    @Test
    void blankInviteCodeMeansOrganicSignup() {
        AppUser user = AppUser.create("0x0000000000000000000000000000000000000004");

        service.attachOnCreate(user, "   ");

        assertThat(user.getReferrerId()).isNull();
        verify(users, never()).findByInviteCode(any());
    }

    @Test
    void teamMemberIdsDelegatesToRecursiveQuery() {
        List<UUID> members = List.of(UUID.randomUUID(), UUID.randomUUID());
        when(users.findTeamMemberIds(userId)).thenReturn(members);

        assertThat(service.teamMemberIds(userId)).containsExactlyElementsOf(members);
    }

    @Test
    void referralViewReportsCodeCountAndInvitees() {
        UUID userId = UUID.randomUUID();
        AppUser user = AppUser.create("0x0000000000000000000000000000000000000005");
        AppUser invitee = AppUser.passwordUser("小明");
        invitee.bindReferrer(userId, Instant.parse("2026-12-01T10:00:00Z"));
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(users.countByReferrerId(userId)).thenReturn(1L);
        when(users.findTop50ByReferrerIdOrderByInvitedAtDesc(userId)).thenReturn(List.of(invitee));

        var view = service.referral(userId);

        assertThat(view.inviteCode()).isEqualTo(user.getInviteCode());
        assertThat(view.invitedCount()).isEqualTo(1);
        assertThat(view.invitees()).hasSize(1);
        assertThat(view.invitees().get(0).displayName()).isEqualTo("小明");
        assertThat(view.invitees().get(0).invitedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
    }

    @Test
    void inviteCodesAreDeterministicReadableAndUnique() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        assertThat(InviteCodes.of(first))
                .isEqualTo(InviteCodes.of(first))
                .hasSize(10)
                .matches("[0-9A-F]{10}");
        assertThat(InviteCodes.of(first)).isNotEqualTo(InviteCodes.of(second));
        assertThat(InviteCodes.normalize("  ab12 ")).isEqualTo("AB12");
    }
}
