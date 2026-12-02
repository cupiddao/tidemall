package com.tidemall.points.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.identity.api.UserApi;
import com.tidemall.points.api.PointsAdminApi;
import com.tidemall.points.api.PointsApi;
import com.tidemall.points.api.PointsErrorCode;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsProduct;
import com.tidemall.points.domain.PointsProductRepository;
import com.tidemall.points.domain.PointsProductStatus;
import com.tidemall.points.domain.PointsRedemption;
import com.tidemall.points.domain.PointsRedemptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
    private UserApi userApi;
    @Mock
    private PaymentPasswordApi paymentPasswordApi;

    private PointsService service;
    private final UUID userId = UUID.randomUUID();
    private final String wallet = "0xabc0000000000000000000000000000000000001";

    @BeforeEach
    void setUp() {
        service = new PointsService(accounts, ledgers, products, redemptions, userApi, paymentPasswordApi);
    }

    @Test
    void grantOpensAccountAndWritesLedger() {
        AuthApi.UserView user = new AuthApi.UserView(userId, wallet, "buyer", null, List.of("BUYER"));
        when(userApi.findByWallet(wallet)).thenReturn(Optional.of(user));
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.empty());
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsAdminApi.PointsAdminView view = service.grant(
                new PointsAdminApi.GrantCommand(wallet, 500, "活动补偿"));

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
        when(userApi.findByWallet(wallet)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.grant(new PointsAdminApi.GrantCommand(wallet, 100, null)))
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
        assertThatThrownBy(() -> service.redeem(userId, UUID.randomUUID(), 100, "123456"))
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

    private static final String COVER_DATA_URL = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    @Test
    void createProductStoresUploadedCoverAsDataUrlInDatabase() {
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.ProductView view = service.createProduct(new PointsAdminApi.CreateProductCommand(
                "上传封面", "副标题", null, COVER_DATA_URL, 100, 10, 1, 0));

        assertThat(view.coverUrl()).isEqualTo(COVER_DATA_URL);
        ArgumentCaptor<PointsProduct> captor = ArgumentCaptor.forClass(PointsProduct.class);
        verify(products).save(captor.capture());
        assertThat(captor.getValue().getCoverUrl()).startsWith("data:image/png;base64,");
    }

    @Test
    void createProductRejectsNonImageCover() {
        assertThatThrownBy(() -> service.createProduct(new PointsAdminApi.CreateProductCommand(
                "封面", null, null, "data:text/plain;base64,AAAA", 100, 10, 1, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
        verify(products, never()).save(any());
    }

    @Test
    void createProductRejectsOversizeCover() {
        String bigBase64 = java.util.Base64.getEncoder().encodeToString(new byte[201 * 1024]);
        String dataUrl = "data:image/png;base64," + bigBase64;

        assertThatThrownBy(() -> service.createProduct(new PointsAdminApi.CreateProductCommand(
                "封面", null, null, dataUrl, 100, 10, 1, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
    }

    @Test
    void createProductRequiresCoverWhenNeitherUploadNorUrlProvided() {
        assertThatThrownBy(() -> service.createProduct(new PointsAdminApi.CreateProductCommand(
                "封面", null, null, null, 100, 10, 1, 0)))
                .isInstanceOfSatisfying(BizException.class, ex -> assertThat(ex.errorCode())
                        .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED));
    }

    @Test
    void updateProductChangesEditableFields() {
        PointsProduct product = PointsProduct.create("旧名称", "旧副标题", "/icons/icon.svg", 100, 10, 2, 0);
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(products.save(any(PointsProduct.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsApi.ProductView view = service.updateProduct(product.getId(),
                new PointsAdminApi.UpdateProductCommand("新名称", "新副标题", "/icons/icon.svg", null, 250, 8, 3, 5));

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
                new PointsAdminApi.UpdateProductCommand("咖啡券", null, "/icons/icon.svg", null, 120, 2, 2, 0)))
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
