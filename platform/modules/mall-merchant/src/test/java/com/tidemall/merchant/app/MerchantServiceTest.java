package com.tidemall.merchant.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.Role;
import com.tidemall.identity.api.UserApi;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.merchant.api.MerchantErrorCode;
import com.tidemall.merchant.domain.Merchant;
import com.tidemall.merchant.domain.MerchantRepository;
import com.tidemall.merchant.domain.MerchantStaff;
import com.tidemall.merchant.domain.MerchantStaffRepository;
import com.tidemall.merchant.domain.MerchantStatus;
import com.tidemall.merchant.domain.MerchantType;
import com.tidemall.merchant.domain.PayoutAddressChange;
import com.tidemall.merchant.domain.PayoutAddressChangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MerchantServiceTest {

    private static final String WALLET = "0x0000000000000000000000000000000000000001";

    @Mock
    private MerchantRepository merchants;

    @Mock
    private MerchantStaffRepository staff;

    @Mock
    private PayoutAddressChangeRepository payoutAddressChanges;

    @Mock
    private UserApi userApi;

    private MerchantService service;

    @BeforeEach
    void setUp() {
        service = new MerchantService(merchants, staff, payoutAddressChanges, userApi);
    }

    @Test
    void applyCreatesPendingMerchantAndOwnerStaff() {
        UUID owner = UUID.randomUUID();
        when(merchants.findFirstByOwnerUserIdAndStatusNot(owner, MerchantStatus.REJECTED))
                .thenReturn(Optional.empty());
        when(merchants.findFirstByOwnerUserIdAndStatus(owner, MerchantStatus.REJECTED))
                .thenReturn(Optional.empty());
        when(merchants.save(any(Merchant.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(staff.findByMerchantIdAndUserId(any(), eq(owner))).thenReturn(Optional.empty());

        MerchantApi.MerchantView view = service.apply(owner, command());

        assertThat(view.status()).isEqualTo("PENDING");
        assertThat(view.slug()).isEqualTo("tide-shop");
        assertThat(view.payoutAddress()).isEqualTo(WALLET);
        verify(userApi).get(owner);
        verify(staff).save(any(MerchantStaff.class));
    }

    @Test
    void applyRejectsDuplicateSlug() {
        UUID owner = UUID.randomUUID();
        when(merchants.findFirstByOwnerUserIdAndStatusNot(owner, MerchantStatus.REJECTED))
                .thenReturn(Optional.empty());
        when(merchants.findFirstByOwnerUserIdAndStatus(owner, MerchantStatus.REJECTED))
                .thenReturn(Optional.empty());
        when(merchants.existsBySlug("tide-shop")).thenReturn(true);

        assertThatThrownBy(() -> service.apply(owner, command()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_SLUG_TAKEN);
    }

    @Test
    void approveGrantsMerchantOwnerRole() {
        UUID owner = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        Merchant pending = Merchant.apply(owner, "Tide Shop", "tide-shop", MerchantType.INDIVIDUAL,
                WALLET, null, null, Map.of());
        when(merchants.findById(pending.getId())).thenReturn(Optional.of(pending));

        MerchantApi.MerchantView view = service.approve(pending.getId(), reviewer);

        assertThat(view.status()).isEqualTo("ACTIVE");
        verify(userApi).grantRole(owner, Role.MERCHANT_OWNER);
    }

    @Test
    void suspendRevokesRoleAndResumeGrantsItBack() {
        UUID owner = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        Merchant merchant = Merchant.apply(owner, "Tide Shop", "tide-shop", MerchantType.INDIVIDUAL,
                WALLET, null, null, Map.of());
        merchant.approve(reviewer);
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));

        service.suspend(merchant.getId(), reviewer, "fraud");
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.SUSPENDED);
        verify(userApi).revokeRole(owner, Role.MERCHANT_OWNER);

        service.resume(merchant.getId(), reviewer);
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.ACTIVE);
        verify(userApi).grantRole(owner, Role.MERCHANT_OWNER);
    }

    @Test
    void updateCommissionPersistsRate() {
        Merchant merchant = Merchant.apply(UUID.randomUUID(), "Tide Shop", "tide-shop",
                MerchantType.INDIVIDUAL, WALLET, null, null, Map.of());
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));

        MerchantApi.MerchantView view = service.updateCommission(merchant.getId(), 850, UUID.randomUUID());

        assertThat(view.commissionBps()).isEqualTo(850);
        assertThat(merchant.getCommissionBps()).isEqualTo(850);
    }

    @Test
    void updateCommissionRejectsOutOfRangeRate() {
        assertThatThrownBy(() -> service.updateCommission(UUID.randomUUID(), 1_001, UUID.randomUUID()))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.updateCommission(UUID.randomUUID(), -1, UUID.randomUUID()))
                .isInstanceOf(BizException.class);
    }

    @Test
    void ownerCanSeeRejectedApplication() {
        UUID owner = UUID.randomUUID();
        Merchant rejected = Merchant.apply(owner, "Tide Shop", "tide-shop", MerchantType.INDIVIDUAL,
                WALLET, null, null, Map.of());
        rejected.reject(UUID.randomUUID(), "missing license");
        when(merchants.findFirstByOwnerUserIdOrderByCreatedAtDesc(owner)).thenReturn(Optional.of(rejected));

        MerchantApi.MerchantView view = service.findByOwner(owner).orElseThrow();

        assertThat(view.status()).isEqualTo("REJECTED");
        assertThat(view.reviewNote()).isEqualTo("missing license");
    }

    @Test
    void memberCheckRejectsOutsider() {
        UUID merchantId = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();
        when(staff.existsByMerchantIdAndUserIdAndStatus(merchantId, outsider, MerchantStaff.STATUS_ACTIVE))
                .thenReturn(false);

        assertThatThrownBy(() -> service.requireMember(merchantId, outsider))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_SCOPE_DENIED);
    }

    @Test
    void updatePayoutAddressRotatesAddressAndAppendsHistory() {
        UUID owner = UUID.randomUUID();
        Merchant merchant = activeMerchant(owner);
        String newAddress = "0x00000000000000000000000000000000000000ff";
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));
        when(merchants.existsByPayoutAddressAndIdNot(newAddress, merchant.getId())).thenReturn(false);
        when(merchants.save(merchant)).thenReturn(merchant);

        MerchantApi.MerchantView view = service.updatePayoutAddress(merchant.getId(), newAddress, owner);

        assertThat(view.payoutAddress()).isEqualTo(newAddress);
        verify(payoutAddressChanges).save(any(PayoutAddressChange.class));
    }

    @Test
    void updatePayoutAddressRejectsNonOwnerActor() {
        Merchant merchant = activeMerchant(UUID.randomUUID());
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));

        assertThatThrownBy(() -> service.updatePayoutAddress(merchant.getId(),
                "0x00000000000000000000000000000000000000ff", UUID.randomUUID()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_SCOPE_DENIED);
    }

    @Test
    void updatePayoutAddressRejectsInactiveMerchant() {
        UUID owner = UUID.randomUUID();
        Merchant pending = Merchant.apply(owner, "Tide Shop", "tide-shop", MerchantType.INDIVIDUAL,
                WALLET, null, null, Map.of());
        when(merchants.findById(pending.getId())).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.updatePayoutAddress(pending.getId(),
                "0x00000000000000000000000000000000000000ff", owner))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_INACTIVE);
    }

    @Test
    void updatePayoutAddressRejectsAddressBoundToAnotherMerchant() {
        UUID owner = UUID.randomUUID();
        Merchant merchant = activeMerchant(owner);
        String newAddress = "0x00000000000000000000000000000000000000ff";
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));
        when(merchants.existsByPayoutAddressAndIdNot(newAddress, merchant.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.updatePayoutAddress(merchant.getId(), newAddress, owner))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_TAKEN);
    }

    @Test
    void updatePayoutAddressRejectsMalformedAddress() {
        UUID owner = UUID.randomUUID();
        Merchant merchant = activeMerchant(owner);
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));

        assertThatThrownBy(() -> service.updatePayoutAddress(merchant.getId(), "0x1234", owner))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID);
    }

    @Test
    void payoutAddressHistoryIsScopedAndMapped() {
        UUID owner = UUID.randomUUID();
        Merchant merchant = activeMerchant(owner);
        PayoutAddressChange change = PayoutAddressChange.record(merchant.getId(), WALLET,
                "0x00000000000000000000000000000000000000ff", owner);
        when(merchants.findById(merchant.getId())).thenReturn(Optional.of(merchant));
        when(payoutAddressChanges.findByMerchantId(eq(merchant.getId()), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(change)));

        MerchantApi.PayoutAddressChangeView view = service.payoutAddressChanges(merchant.getId(), 1, 20)
                .items().getFirst();

        assertThat(view.merchantId()).isEqualTo(merchant.getId());
        assertThat(view.oldAddress()).isEqualTo(WALLET);
        assertThat(view.newAddress()).isEqualTo("0x00000000000000000000000000000000000000ff");
        assertThat(view.changedBy()).isEqualTo(owner);
    }

    private static Merchant activeMerchant(UUID owner) {
        Merchant merchant = Merchant.apply(owner, "Tide Shop", "tide-shop", MerchantType.INDIVIDUAL,
                WALLET, null, null, Map.of());
        merchant.approve(UUID.randomUUID());
        return merchant;
    }

    private static MerchantApi.ApplyCommand command() {
        return new MerchantApi.ApplyCommand("Tide Shop", "tide-shop", "INDIVIDUAL",
                WALLET, "Alice", "10086", Map.of("idCard", "x"));
    }
}
