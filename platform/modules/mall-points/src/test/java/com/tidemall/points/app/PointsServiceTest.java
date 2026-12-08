package com.tidemall.points.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.identity.api.ReferralApi;
import com.tidemall.identity.api.UserApi;
import com.tidemall.points.api.PointsAdminApi;
import com.tidemall.points.api.PointsApi;
import com.tidemall.points.api.PointsErrorCode;
import com.tidemall.points.domain.GrantSearchRepository;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsProduct;
import com.tidemall.points.domain.PointsProductRepository;
import com.tidemall.points.domain.PointsProductStatus;
import com.tidemall.points.domain.PointsRedemption;
import com.tidemall.points.domain.PointsRedemptionRepository;
import com.tidemall.points.domain.PointsYieldPosition;
import com.tidemall.points.domain.PointsYieldPositionRepository;
import com.tidemall.points.domain.PointsCatalogRedemptionRepository;
import com.tidemall.points.domain.YieldSearchRepository;
import com.tidemall.points.domain.PointsRedemptionSearchRepository;
import com.tidemall.points.domain.RedemptionQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PointsServiceTest {

    @Mock
    private PointsAccountRepository accounts;
    @Mock
    private PointsLedgerRepository ledgers;
    @Mock
    private PointsProductRepository products;
    @Mock
    private PointsRedemptionRepository redemptions;
    @Mock
    private PointsRedemptionSearchRepository redemptionSearch;
    @Mock
    private GrantSearchRepository grantSearch;
    @Mock
    private YieldSearchRepository yieldSearchRepository;
    @Mock
    private PointsCatalogRedemptionRepository catalogRedemptions;
    @Mock
    private PointsYieldPositionRepository yieldPositions;
    @Mock
    private UserApi userApi;
    @Mock
    private PaymentPasswordApi paymentPasswordApi;
    @Mock
    private ReferralApi referralApi;

    private PointsService service;
    private final UUID userId = UUID.randomUUID();
    private final String wallet = "0xabc0000000000000000000000000000000000001";

    @BeforeEach
    void setUp() {
        service = new PointsService(accounts, ledgers, products, redemptions, redemptionSearch, grantSearch,
                yieldPositions, catalogRedemptions, yieldSearchRepository, userApi, paymentPasswordApi, referralApi, new PointsYieldProperties());
    }

    @Test
    void grantOpensAccountAndWritesLedger() {
        AuthApi.UserView user = new AuthApi.UserView(userId, 20010L, wallet, "buyer", null, List.of("BUYER"));
        when(userApi.findByUserNo(20010L)).thenReturn(Optional.of(user));
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.empty());
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsAdminApi.PointsAdminView view = service.grant(
                new PointsAdminApi.GrantCommand("20010", 500, "活动补偿"));

        assertThat(view.userId()).isEqualTo(userId);
        assertThat(view.wallet()).isEqualTo(wallet);
        assertThat(view.balance()).isEqualTo(500);
        assertThat(view.earnedTotal()).isEqualTo(500);

        ArgumentCaptor<PointsLedger> captor = ArgumentCaptor.forClass(PointsLedger.class);
        verify(ledgers).save(captor.capture());
        assertThat(captor.getValue().getType().name()).isEqualTo("GRANT");
        assertThat(captor.getValue().getDelta()).isEqualTo(500);
        assertThat(captor.getValue().getBalanceAfter()).isEqualTo(500);
        assertThat(captor.getValue().getRemark()).isEqualTo("活动补偿");
    }

    @Test
    void grantRejectsUnknownWallet() {
        when(userApi.findByUserNo(99999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.grant(new PointsAdminApi.GrantCommand("99999", 100, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PointsErrorCode.POINTS_USER_NOT_FOUND);
        verify(accounts, never()).save(any());
    }

    @Test
    void redeemDebitsPointsAndConsumesStock() {
        PointsProduct product = PointsProduct.create("咖啡券", "中杯", "/icons/icon.svg", 120, 5, 1, 0);
        PointsAccount account = PointsAccount.open(userId);
        account.credit(500);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(redemptions.sumQuantityByUserIdAndProductId(userId, product.getId())).thenReturn(0L);
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.of(account));
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));
        when(redemptions.save(any(PointsRedemption.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.RedemptionView view = service.redeem(userId, product.getId(), 1, "123456");

        assertThat(view.pointsCost()).isEqualTo(120);
        assertThat(view.status()).isEqualTo("COMPLETED");
        assertThat(account.getBalance()).isEqualTo(380);
        assertThat(product.getExchanged()).isEqualTo(1);

        ArgumentCaptor<PointsLedger> captor = ArgumentCaptor.forClass(PointsLedger.class);
        verify(ledgers).save(captor.capture());
        assertThat(captor.getValue().getDelta()).isEqualTo(-120);
        assertThat(captor.getValue().getBalanceAfter()).isEqualTo(380);
        assertThat(captor.getValue().getRefType()).isEqualTo("REDEMPTION");

        ArgumentCaptor<PointsYieldPosition> positionCaptor =
                ArgumentCaptor.forClass(PointsYieldPosition.class);
        verify(yieldPositions).save(positionCaptor.capture());
        assertThat(positionCaptor.getValue().getPrincipal()).isEqualTo(120);
        assertThat(positionCaptor.getValue().getProductTitle()).isEqualTo("咖啡券");
        assertThat(positionCaptor.getValue().getUserId()).isEqualTo(userId);
        assertThat(positionCaptor.getValue().getStatus().name()).isEqualTo("ACTIVE");
    }

    @Test
    void redeemMultipleQuantitiesChargesAndConsumesPerUnit() {
        PointsProduct product = PointsProduct.create("咖啡券", "中杯", "/icons/icon.svg", 120, 5, 3, 0);
        PointsAccount account = PointsAccount.open(userId);
        account.credit(1000);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(redemptions.sumQuantityByUserIdAndProductId(userId, product.getId())).thenReturn(0L);
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.of(account));
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));
        when(redemptions.save(any(PointsRedemption.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.RedemptionView view = service.redeem(userId, product.getId(), 3, "123456");

        assertThat(view.quantity()).isEqualTo(3);
        assertThat(view.pointsCost()).isEqualTo(360);
        assertThat(account.getBalance()).isEqualTo(640);
        assertThat(product.getExchanged()).isEqualTo(3);
        ArgumentCaptor<PointsLedger> captor = ArgumentCaptor.forClass(PointsLedger.class);
        verify(ledgers).save(captor.capture());
        assertThat(captor.getValue().getDelta()).isEqualTo(-360);
    }

    @Test
    void redeemRejectsQuantityBeyondRemainingStock() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 5, 0);
        product.exchange(4);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.redeem(userId, product.getId(), 2, "123456"))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(PointsErrorCode.POINTS_PRODUCT_SOLD_OUT));
    }

    @Test
    void redeemRejectsQuantityBeyondPerUserLimit() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 10, 2, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(redemptions.sumQuantityByUserIdAndProductId(userId, product.getId())).thenReturn(1L);

        assertThatThrownBy(() -> service.redeem(userId, product.getId(), 2, "123456"))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(PointsErrorCode.POINTS_LIMIT_REACHED));
    }

    @Test
    void redeemRejectsInvalidQuantity() {
        assertThatThrownBy(() -> service.redeem(userId, UUID.randomUUID(), 0, "123456"))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> service.redeem(userId, UUID.randomUUID(), 1_000_001, "123456"))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
    }

    @Test
    void redeemRejectsInsufficientBalance() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 1, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(redemptions.sumQuantityByUserIdAndProductId(userId, product.getId())).thenReturn(0L);
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redeem(userId, product.getId(), 1, "123456"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PointsErrorCode.POINTS_INSUFFICIENT);
        verify(redemptions, never()).save(any());
    }

    @Test
    void redeemRejectsSoldOutProduct() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 0, 1, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.redeem(userId, product.getId(), 1, "123456"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PointsErrorCode.POINTS_PRODUCT_SOLD_OUT);
    }

    @Test
    void redeemRejectsWhenPerUserLimitReached() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 1, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(redemptions.sumQuantityByUserIdAndProductId(userId, product.getId())).thenReturn(1L);

        assertThatThrownBy(() -> service.redeem(userId, product.getId(), 1, "123456"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PointsErrorCode.POINTS_LIMIT_REACHED);
    }

    @Test
    void redeemRejectsInvalidPaymentPasswordBeforeTouchingPoints() {
        UUID productId = UUID.randomUUID();
        doThrow(new BizException(com.tidemall.identity.api.AuthErrorCode.INVALID_PAYMENT_PASSWORD,
                "支付密码错误")).when(paymentPasswordApi).verify(userId, "000000");

        assertThatThrownBy(() -> service.redeem(userId, productId, 1, "000000"))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.identity.api.AuthErrorCode.INVALID_PAYMENT_PASSWORD));

        verify(paymentPasswordApi).verify(userId, "000000");
        verify(products, never()).findByIdForUpdate(any());
        verify(accounts, never()).save(any());
        verify(redemptions, never()).save(any());
    }

    /** 仅用于在测试里构造商品，避免影响其它用例的 local 变量。 */
    private static final class AppUserProduct {
        private final PointsProduct product = PointsProduct.create("筛选测试商品", null, "/icons/icon.svg", 50, 10, 2, 0);
    }

    private static final String COVER_DATA_URL = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    @Test
    void createProductStoresCoverUrlFromObjectStorage() {
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.ProductView view = service.createProduct(new PointsAdminApi.CreateProductCommand(
                "上传封面", "副标题", "http://localhost:9000/tidemall/points/a.png", 100, 10, 1, 0));

        assertThat(view.coverUrl()).isEqualTo("http://localhost:9000/tidemall/points/a.png");
        ArgumentCaptor<PointsProduct> captor = ArgumentCaptor.forClass(PointsProduct.class);
        verify(products).save(captor.capture());
        assertThat(captor.getValue().getCoverUrl()).startsWith("http://localhost:9000/");
    }

    @Test
    void createProductStillAcceptsLegacyBase64Cover() {
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.ProductView view = service.createProduct(new PointsAdminApi.CreateProductCommand(
                "历史封面", null, COVER_DATA_URL, 100, 10, 1, 0));

        assertThat(view.coverUrl()).isEqualTo(COVER_DATA_URL);
    }

    @Test
    void createProductRejectsNonImageLegacyCover() {
        assertThatThrownBy(() -> service.createProduct(new PointsAdminApi.CreateProductCommand(
                "封面", null, "data:text/plain;base64,AAAA", 100, 10, 1, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
        verify(products, never()).save(any());
    }

    @Test
    void createProductRejectsOversizeLegacyCover() {
        String bigBase64 = java.util.Base64.getEncoder().encodeToString(new byte[201 * 1024]);
        String dataUrl = "data:image/png;base64," + bigBase64;

        assertThatThrownBy(() -> service.createProduct(new PointsAdminApi.CreateProductCommand(
                "封面", null, dataUrl, 100, 10, 1, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
    }

    @Test
    void createProductRequiresCoverUrl() {
        assertThatThrownBy(() -> service.createProduct(new PointsAdminApi.CreateProductCommand(
                "封面", null, null, 100, 10, 1, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
    }

    @Test
    void teamRedemptionsReturnsEmptyWhenNoTeamMembers() {
        when(referralApi.teamMemberIds(userId)).thenReturn(List.of());

        PointsApi.TeamRedemptionsView view = service.teamRedemptions(userId, 1, 10);

        assertThat(view.teamSize()).isZero();
        assertThat(view.items()).isEmpty();
        assertThat(view.total()).isZero();
        verify(redemptionSearch, never()).search(any(), any());
    }

    @Test
    void teamRedemptionsMapsMemberIdentityAndProduct() {
        UUID memberId = UUID.randomUUID();
        PointsProduct product = PointsProduct.create("团队商品", null, "/icons/icon.svg", 80, 10, 5, 0);
        PointsRedemption redemption = PointsRedemption.complete(memberId, product, 2);
        when(referralApi.teamMemberIds(userId)).thenReturn(List.of(memberId));
        when(redemptionSearch.search(eq(RedemptionQuery.of(null, null, null, null, List.of(memberId))),
                eq(PageRequest.of(0, 10)))).thenReturn(new PageImpl<>(List.of(redemption)));
        when(userApi.findByIds(List.of(memberId))).thenReturn(Map.of(memberId,
                new com.tidemall.identity.api.AuthApi.UserView(memberId, null, null, "团队成员", null, List.of("BUYER"))));
        when(userApi.findLoginNames(List.of(memberId))).thenReturn(Map.of(memberId, "member.demo"));

        PointsApi.TeamRedemptionsView view = service.teamRedemptions(userId, 1, 10);

        assertThat(view.teamSize()).isEqualTo(1);
        assertThat(view.total()).isEqualTo(1);
        assertThat(view.items()).hasSize(1);
        var item = view.items().get(0);
        assertThat(item.userId()).isEqualTo(memberId);
        assertThat(item.loginName()).isEqualTo("member.demo");
        assertThat(item.nickname()).isEqualTo("团队成员");
        assertThat(item.productTitle()).isEqualTo("团队商品");
        assertThat(item.quantity()).isEqualTo(2);
        assertThat(item.pointsCost()).isEqualTo(160);
    }

    @Test
    void searchGrantsMapsUserInfoAndFiltersByKeyword() {
        UUID target = UUID.randomUUID();
        PointsLedger ledger = PointsLedger.grant(target, 300, 800, "活动补偿");
        AuthApi.UserView user = new AuthApi.UserView(target, null, wallet, "爱丽丝", null, List.of("BUYER"));
        when(userApi.search("alice", 100)).thenReturn(List.of(user));
        when(grantSearch.search(List.of(target), null, null, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(ledger)));
        when(userApi.findByIds(List.of(target))).thenReturn(Map.of(target, user));
        when(userApi.findLoginNames(List.of(target))).thenReturn(Map.of(target, "alice.demo"));

        var page = service.searchGrants("alice", null, null, 1, 10);

        assertThat(page.total()).isEqualTo(1);
        var item = page.items().get(0);
        assertThat(item.userId()).isEqualTo(target);
        assertThat(item.wallet()).isEqualTo(wallet);
        assertThat(item.loginName()).isEqualTo("alice.demo");
        assertThat(item.nickname()).isEqualTo("爱丽丝");
        assertThat(item.points()).isEqualTo(300);
        assertThat(item.balanceAfter()).isEqualTo(800);
        assertThat(item.remark()).isEqualTo("活动补偿");
    }

    @Test
    void searchGrantsReturnsEmptyWhenKeywordMatchesNoUser() {
        when(userApi.search("nobody", 100)).thenReturn(List.of());

        var page = service.searchGrants("nobody", null, null, 1, 10);

        assertThat(page.total()).isZero();
        verify(grantSearch, never()).search(any(), any(), any(), any());
    }

    @Test
    void searchRedemptionsFiltersByTeamMembers() {
        UUID ownerId = UUID.randomUUID();
        UUID memberA = UUID.randomUUID();
        UUID memberB = UUID.randomUUID();
        AppUserProduct fixture = new AppUserProduct();
        PointsRedemption redemption = PointsRedemption.complete(memberA, fixture.product, 1);
        when(userApi.findByUserNo(20000L)).thenReturn(Optional.of(
                new com.tidemall.identity.api.AuthApi.UserView(ownerId, 20000L, "0xowner", "团长", null, List.of("BUYER"))));
        when(referralApi.teamMemberIds(ownerId)).thenReturn(List.of(memberA, memberB));
        when(redemptionSearch.search(eq(RedemptionQuery.of(null, null, null, null, List.of(memberA, memberB))),
                eq(PageRequest.of(0, 10)))).thenReturn(new PageImpl<>(List.of(redemption)));
        when(userApi.findByIds(List.of(memberA))).thenReturn(Map.of(memberA,
                new com.tidemall.identity.api.AuthApi.UserView(memberA, null, null, "成员A", null, List.of("BUYER"))));
        when(userApi.findLoginNames(List.of(memberA))).thenReturn(Map.of(memberA, "member.a"));

        var page = service.searchRedemptions(null, "20000", null, null, null, null, 1, 10);

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items().get(0).nickname()).isEqualTo("成员A");
        assertThat(page.items().get(0).loginName()).isEqualTo("member.a");
    }

    @Test
    void searchRedemptionsReturnsEmptyWhenTeamHasNoMembers() {
        UUID ownerId = UUID.randomUUID();
        when(userApi.findByLoginName("owner.demo")).thenReturn(Optional.of(
                new com.tidemall.identity.api.AuthApi.UserView(ownerId, null, null, "团长", null, List.of("BUYER"))));
        when(referralApi.teamMemberIds(ownerId)).thenReturn(List.of());

        var page = service.searchRedemptions(null, "owner.demo", null, null, null, null, 1, 10);

        assertThat(page.total()).isZero();
        verify(redemptionSearch, never()).search(any(), any());
    }

    @Test
    void teamSummaryReportsSizeAndOwner() {
        UUID ownerId = UUID.randomUUID();
        when(userApi.findByLoginName("owner.demo")).thenReturn(Optional.of(
                new com.tidemall.identity.api.AuthApi.UserView(ownerId, null, null, "团长", null, List.of("BUYER"))));
        when(referralApi.teamMemberIds(ownerId)).thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
        when(userApi.findLoginNames(List.of(ownerId))).thenReturn(Map.of(ownerId, "owner.demo"));

        PointsAdminApi.TeamSummaryView summary = service.teamSummary("owner.demo");

        assertThat(summary.ownerId()).isEqualTo(ownerId);
        assertThat(summary.teamSize()).isEqualTo(2);
        assertThat(summary.loginName()).isEqualTo("owner.demo");
    }

    @Test
    void searchRedemptionsFiltersByKeywordAndMapsUserInfo() {
        AppUserProduct fixture = new AppUserProduct();
        PointsProduct product = fixture.product;
        PointsRedemption redemption = PointsRedemption.complete(userId, product, 2);
        when(userApi.search("alice", 100)).thenReturn(List.of(
                new com.tidemall.identity.api.AuthApi.UserView(userId, null, null, "爱丽丝", null, List.of("BUYER"))));
        when(redemptionSearch.search(eq(RedemptionQuery.of(null, null, null, null, List.of(userId))),
                eq(PageRequest.of(0, 10)))).thenReturn(new PageImpl<>(List.of(redemption)));
        when(userApi.findByIds(List.of(userId))).thenReturn(Map.of(userId,
                new com.tidemall.identity.api.AuthApi.UserView(userId, null, null, "爱丽丝", null, List.of("BUYER"))));
        when(userApi.findLoginNames(List.of(userId))).thenReturn(Map.of(userId, "alice.demo"));

        var page = service.searchRedemptions("alice", null, null, null, null, null, 1, 10);

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).hasSize(1);
        var item = page.items().get(0);
        assertThat(item.userId()).isEqualTo(userId);
        assertThat(item.nickname()).isEqualTo("爱丽丝");
        assertThat(item.loginName()).isEqualTo("alice.demo");
        assertThat(item.wallet()).isNull();
        assertThat(item.quantity()).isEqualTo(2);
        assertThat(item.productTitle()).isEqualTo(product.getTitle());
    }

    @Test
    void searchRedemptionsReturnsEmptyWhenKeywordHasNoMatch() {
        when(userApi.search("nobody", 100)).thenReturn(List.of());

        var page = service.searchRedemptions("nobody", null, null, null, null, null, 1, 10);

        assertThat(page.total()).isZero();
        assertThat(page.items()).isEmpty();
        verify(redemptionSearch, never()).search(any(), any());
    }

    @Test
    void searchRedemptionsRejectsUnknownStatus() {
        assertThatThrownBy(() -> service.searchRedemptions(null, null, null, "UNKNOWN", null, null, 1, 10))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
    }

    @Test
    void updateProductChangesEditableFields() {
        PointsProduct product = PointsProduct.create("旧名称", "旧副标题", "/icons/icon.svg", 100, 10, 2, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.ProductView view = service.updateProduct(product.getId(),
                new PointsAdminApi.UpdateProductCommand("新名称", "新副标题", "/icons/icon.svg", 250, 8, 3, 5));

        assertThat(view.title()).isEqualTo("新名称");
        assertThat(view.pointsPrice()).isEqualTo(250);
        assertThat(view.stock()).isEqualTo(8);
        assertThat(view.perUserLimit()).isEqualTo(3);
        assertThat(view.sort()).isEqualTo(5);
    }

    @Test
    void updateProductRejectsStockBelowExchanged() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 2, 0);
        product.exchange(3);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.updateProduct(product.getId(),
                new PointsAdminApi.UpdateProductCommand("咖啡券", null, "/icons/icon.svg", 120, 2, 2, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
        verify(products, never()).save(any());
    }

    @Test
    void deleteProductIsLogicalAndIdempotent() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 2, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deleteProduct(product.getId());

        assertThat(product.isDeleted()).isTrue();
        assertThat(product.getDeletedAt()).isNotNull();
        assertThat(product.getStatus()).isEqualTo(PointsProductStatus.INACTIVE);
        verify(products, times(1)).save(product);

        service.deleteProduct(product.getId());
        verify(products, times(1)).save(product);
    }

    @Test
    void redeemRejectsDeletedProduct() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 2, 0);
        product.softDelete(Instant.now());
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.redeem(userId, product.getId(), 1, "123456"))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(PointsErrorCode.POINTS_PRODUCT_NOT_FOUND));
        verify(accounts, never()).save(any());
    }

    @Test
    void changeProductStatusLocksRowInsteadOfFullRowUpdate() {
        PointsProduct product = PointsProduct.create("咖啡券", null, "/icons/icon.svg", 120, 5, 1, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.ProductView view = service.changeProductStatus(product.getId(),
                new PointsAdminApi.ChangeStatusCommand("INACTIVE"));

        assertThat(view.status()).isEqualTo("INACTIVE");
        verify(products).findByIdForUpdate(product.getId());
        verify(products, never()).findById(any());
    }

    @Test
    void accountWithoutLedgerReturnsZeroBalance() {
        when(accounts.findById(userId)).thenReturn(Optional.empty());

        PointsApi.AccountView view = service.account(userId);

        assertThat(view.balance()).isZero();
        assertThat(view.earnedTotal()).isZero();
        assertThat(view.spentTotal()).isZero();
    }
}
