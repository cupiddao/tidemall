package com.tidemall.marketing.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.marketing.api.MarketingAdminApi;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.marketing.api.MarketingErrorCode;
import com.tidemall.marketing.domain.Banner;
import com.tidemall.marketing.domain.BannerRepository;
import com.tidemall.marketing.domain.Coupon;
import com.tidemall.marketing.domain.CouponClaim;
import com.tidemall.marketing.domain.CouponClaimRepository;
import com.tidemall.marketing.domain.CouponClaimStatus;
import com.tidemall.marketing.domain.CouponRepository;
import com.tidemall.marketing.domain.CouponType;
import com.tidemall.marketing.domain.FlashSale;
import com.tidemall.marketing.domain.FlashSaleItem;
import com.tidemall.marketing.domain.FlashSaleItemRepository;
import com.tidemall.marketing.domain.FlashSaleRepository;
import com.tidemall.marketing.domain.HomeFloor;
import com.tidemall.marketing.domain.HomeFloorRepository;
import com.tidemall.marketing.domain.MarketingStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class MarketingService implements MarketingApi, MarketingAdminApi {

    private final BannerRepository banners;
    private final HomeFloorRepository floors;
    private final FlashSaleRepository flashSales;
    private final FlashSaleItemRepository flashSaleItems;
    private final CouponRepository coupons;
    private final CouponClaimRepository claims;
    private final CatalogApi catalogApi;

    public MarketingService(BannerRepository banners, HomeFloorRepository floors,
                            FlashSaleRepository flashSales, FlashSaleItemRepository flashSaleItems,
                            CouponRepository coupons, CouponClaimRepository claims, CatalogApi catalogApi) {
        this.banners = banners;
        this.floors = floors;
        this.flashSales = flashSales;
        this.flashSaleItems = flashSaleItems;
        this.coupons = coupons;
        this.claims = claims;
        this.catalogApi = catalogApi;
    }

    @Override
    public HomeView home(UUID userId) {
        return new HomeView(activeBanners(), floors.findByStatusOrderBySortAsc(MarketingStatus.ACTIVE).stream()
                .map(MarketingService::toFloorView).toList(), activeFlashSales(), activeCoupons(userId));
    }

    @Override
    public List<BannerView> activeBanners() {
        Instant now = Instant.now();
        return banners.findByStatusOrderBySortAsc(MarketingStatus.ACTIVE).stream()
                .filter(banner -> within(banner.getStartsAt(), banner.getEndsAt(), now))
                .map(MarketingService::toBannerView)
                .toList();
    }

    @Override
    public List<FlashSaleView> activeFlashSales() {
        Instant now = Instant.now();
        return flashSales.findByStatusOrderByStartsAtDesc(MarketingStatus.ACTIVE).stream()
                .filter(sale -> sale.isActive(now))
                .map(this::toFlashSaleView)
                .toList();
    }

    @Override
    public List<CouponView> activeCoupons(UUID userId) {
        Instant now = Instant.now();
        return coupons.findByStatusOrderByCreatedAtDesc(MarketingStatus.ACTIVE).stream()
                .filter(coupon -> coupon.isActive(now) && coupon.hasRemaining())
                .map(coupon -> toCouponView(coupon, userId))
                .toList();
    }

    @Override
    @Transactional
    public CouponView claim(UUID userId, UUID couponId) {
        requireUser(userId);
        if (couponId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "couponId is required");
        }
        Coupon coupon = coupons.findById(couponId)
                .orElseThrow(() -> new BizException(MarketingErrorCode.MARKETING_COUPON_NOT_FOUND,
                        "coupon not found"));
        Instant now = Instant.now();
        if (!coupon.isActive(now)) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_INACTIVE, "coupon is not active");
        }
        if (!coupon.hasRemaining()) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_SOLD_OUT, "coupon is sold out");
        }
        if (claims.countByCouponIdAndUserId(couponId, userId) >= coupon.getPerUserLimit()) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_ALREADY_CLAIMED,
                    "coupon claim limit reached");
        }
        coupon.claim();
        coupons.save(coupon);
        try {
            claims.save(CouponClaim.claim(couponId, userId));
        } catch (DataIntegrityViolationException ex) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_ALREADY_CLAIMED,
                    "coupon already claimed");
        }
        return toCouponView(coupon, userId);
    }

    @Override
    public List<CouponClaimView> myCoupons(UUID userId, String status) {
        requireUser(userId);
        CouponClaimStatus filter = status == null || status.isBlank()
                ? CouponClaimStatus.UNUSED
                : parseClaimStatus(status);
        return claims.findByUserIdAndStatusOrderByCreatedAtDesc(userId, filter).stream()
                .map(claim -> coupons.findById(claim.getCouponId())
                        .map(coupon -> toClaimView(claim, coupon))
                        .orElse(null))
                .filter(view -> view != null)
                .toList();
    }

    @Override
    public CouponApplication applyCoupon(UUID userId, String code, long subtotalMinor, UUID merchantId,
                                         List<UUID> spuIds) {
        requireUser(userId);
        Coupon coupon = requireActiveCoupon(code, Instant.now());
        if (coupon.getMerchantId() != null && !coupon.getMerchantId().equals(merchantId)) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_MERCHANT_MISMATCH,
                    "coupon is not applicable to this merchant");
        }
        if (subtotalMinor < coupon.getMinSpendMinor()) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_MIN_SPEND,
                    "order amount does not meet coupon threshold");
        }
        if (coupon.getCategoryId() != null) {
            if (spuIds == null || spuIds.isEmpty()) {
                throw new BizException(MarketingErrorCode.MARKETING_COUPON_INVALID,
                        "coupon requires category-scoped items");
            }
            for (UUID spuId : spuIds) {
                UUID categoryId = catalogApi.categoryId(spuId);
                if (!coupon.getCategoryId().equals(categoryId)) {
                    throw new BizException(MarketingErrorCode.MARKETING_COUPON_MERCHANT_MISMATCH,
                            "coupon is not applicable to this category");
                }
            }
        }
        CouponClaim claim = claims.findFirstByCouponIdAndUserIdAndStatus(coupon.getId(), userId,
                        CouponClaimStatus.UNUSED)
                .orElseThrow(() -> new BizException(MarketingErrorCode.MARKETING_COUPON_NOT_CLAIMED,
                        "coupon is not claimed or already used"));
        return new CouponApplication(coupon.getId(), coupon.getCode(), coupon.discountFor(subtotalMinor));
    }

    @Override
    @Transactional
    public void redeemCoupon(UUID userId, String code, UUID orderId) {
        if (code == null || code.isBlank()) {
            return;
        }
        Coupon coupon = requireActiveCoupon(code, Instant.now());
        CouponClaim claim = claims.findFirstByCouponIdAndUserIdAndStatus(coupon.getId(), userId,
                        CouponClaimStatus.UNUSED)
                .orElseThrow(() -> new BizException(MarketingErrorCode.MARKETING_COUPON_NOT_CLAIMED,
                        "coupon is not claimed or already used"));
        if (claims.markUsed(claim.getId(), orderId, Instant.now()) != 1) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_NOT_CLAIMED,
                    "coupon is already used");
        }
    }

    @Override
    public Optional<Long> flashPrice(UUID skuId) {
        if (skuId == null) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        List<UUID> activeSaleIds = flashSales.findByStatusOrderByStartsAtDesc(MarketingStatus.ACTIVE).stream()
                .filter(sale -> sale.isActive(now))
                .map(FlashSale::getId)
                .toList();
        if (activeSaleIds.isEmpty()) {
            return Optional.empty();
        }
        return flashSaleItems.findBySaleIdInAndSkuIdOrderBySalePriceMinorAsc(activeSaleIds, skuId).stream()
                .filter(item -> item.getStock() > item.getSold())
                .findFirst()
                .map(FlashSaleItem::getSalePriceMinor);
    }

    @Override
    @Transactional
    public void reserveFlash(UUID skuId, int qty) {
        if (skuId == null || qty < 1) {
            return;
        }
        Instant now = Instant.now();
        List<UUID> activeSaleIds = flashSales.findByStatusOrderByStartsAtDesc(MarketingStatus.ACTIVE).stream()
                .filter(sale -> sale.isActive(now)).map(FlashSale::getId).toList();
        if (activeSaleIds.isEmpty()) {
            return;
        }
        List<FlashSaleItem> items = flashSaleItems
                .findBySaleIdInAndSkuIdOrderBySalePriceMinorAsc(activeSaleIds, skuId);
        if (items.isEmpty()) {
            return;
        }
        if (flashSaleItems.reserve(items.getFirst().getId(), qty) != 1) {
            throw new BizException(MarketingErrorCode.MARKETING_FLASH_SOLD_OUT,
                    "flash sale stock is exhausted");
        }
    }

    @Override
    @Transactional
    public void releaseFlash(UUID skuId, int qty) {
        if (skuId == null || qty < 1) {
            return;
        }
        flashSaleItems.findBySkuIdOrderBySalePriceMinorAsc(skuId).stream()
                .filter(item -> item.getSold() >= qty)
                .findFirst()
                .ifPresent(item -> flashSaleItems.release(item.getId(), qty));
    }

    @Override
    @Transactional
    public BannerView createBanner(CreateBannerCommand command) {
        validateWindow(command.startsAt(), command.endsAt());
        return toBannerView(banners.save(Banner.create(command.title().trim(), command.imageUrl().trim(),
                command.linkType().trim(), trimToNull(command.linkValue()),
                command.sort() == null ? 0 : command.sort(), command.startsAt(), command.endsAt())));
    }

    @Override
    public List<BannerView> listBanners() {
        return banners.findByStatusOrderBySortAsc(MarketingStatus.ACTIVE).stream()
                .map(MarketingService::toBannerView)
                .toList();
    }

    @Override
    @Transactional
    public FloorView createFloor(CreateFloorCommand command) {
        if (floors.findByCode(command.code().trim()).isPresent()) {
            throw new BizException(MarketingErrorCode.MARKETING_ITEM_INVALID, "floor code already exists");
        }
        HomeFloor floor = HomeFloor.create(command.code().trim(), command.title().trim(),
                trimToNull(command.subtitle()), command.floorType().trim(), command.config(),
                command.sort() == null ? 0 : command.sort());
        return toFloorView(floors.save(floor));
    }

    @Override
    public List<FloorView> listFloors() {
        return floors.findByStatusOrderBySortAsc(MarketingStatus.ACTIVE).stream()
                .map(MarketingService::toFloorView)
                .toList();
    }

    @Override
    @Transactional
    public FlashSaleView createFlashSale(CreateFlashSaleCommand command) {
        if (!command.endsAt().isAfter(command.startsAt())) {
            throw new BizException(MarketingErrorCode.MARKETING_TIME_INVALID, "endsAt must be after startsAt");
        }
        FlashSale sale = flashSales.save(FlashSale.create(command.title().trim(), command.startsAt(),
                command.endsAt()));
        List<FlashSaleItem> items = new ArrayList<>();
        Set<UUID> seenSkus = new HashSet<>();
        int sort = 0;
        for (FlashSaleItemCommand item : command.items()) {
            if (!seenSkus.add(item.skuId())) {
                throw new BizException(MarketingErrorCode.MARKETING_ITEM_INVALID, "duplicate sku in flash sale");
            }
            CatalogApi.SkuSnapshot sku = catalogApi.findSkuSnapshot(item.skuId())
                    .orElseThrow(() -> new BizException(MarketingErrorCode.MARKETING_ITEM_INVALID,
                            "sku not found: " + item.skuId()));
            items.add(FlashSaleItem.create(sale.getId(), sku.spuId(), sku.skuId(), item.salePriceMinor(),
                    item.originalPriceMinor() == null ? sku.priceMinor() : item.originalPriceMinor(),
                    item.stock() == null ? 100 : item.stock(), item.sort() == null ? sort++ : item.sort()));
        }
        flashSaleItems.saveItems(items);
        return toFlashSaleView(sale, items);
    }

    @Override
    public List<FlashSaleView> listFlashSales() {
        return flashSales.findAllByOrderByStartsAtDesc().stream()
                .map(this::toFlashSaleView)
                .toList();
    }

    @Override
    @Transactional
    public MarketingAdminView createCoupon(CreateCouponCommand command) {
        validateWindow(command.startsAt(), command.endsAt());
        CouponType type = parseCouponType(command.type());
        if (type == CouponType.PERCENT && command.value() > 10_000) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_INVALID, "percent cannot exceed 10000 bps");
        }
        if (coupons.findByCode(command.code().trim().toUpperCase(Locale.ROOT)).isPresent()) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_INVALID, "coupon code already exists");
        }
        Coupon coupon = Coupon.create(command.code().trim().toUpperCase(Locale.ROOT), command.name().trim(),
                type, command.value(), command.minSpendMinor(), command.maxDiscountMinor(), command.total(),
                command.perUserLimit(), command.merchantId(), command.categoryId(),
                command.startsAt(), command.endsAt());
        return toAdminView(coupons.save(coupon));
    }

    @Override
    public List<MarketingAdminView> listCoupons() {
        return coupons.findAllByOrderByCreatedAtDesc().stream().map(MarketingService::toAdminView).toList();
    }

    private FlashSaleView toFlashSaleView(FlashSale sale) {
        return toFlashSaleView(sale, flashSaleItems.findBySaleIdOrderBySortAsc(sale.getId()));
    }

    private FlashSaleView toFlashSaleView(FlashSale sale, List<FlashSaleItem> items) {
        return new FlashSaleView(sale.getId(), sale.getTitle(), sale.getStartsAt(), sale.getEndsAt(),
                items.stream().map(this::toFlashItemView).toList());
    }

    private FlashSaleItemView toFlashItemView(FlashSaleItem item) {
        CatalogApi.SkuSnapshot sku = catalogApi.findSkuSnapshot(item.getSkuId()).orElse(null);
        return new FlashSaleItemView(item.getSpuId(), item.getSkuId(),
                sku == null ? "商品" : sku.spuTitle(), sku == null ? null : sku.imageUrl(),
                item.getSalePriceMinor(), item.getOriginalPriceMinor(), item.getStock(), item.getSold(),
                item.getSort());
    }

    private CouponView toCouponView(Coupon coupon, UUID userId) {
        boolean claimed = userId != null && claims.existsByCouponIdAndUserId(coupon.getId(), userId);
        return new CouponView(coupon.getId(), coupon.getCode(), coupon.getName(), coupon.getType().name(),
                coupon.getValue(), coupon.getMinSpendMinor(), coupon.getMaxDiscountMinor(),
                coupon.getStartsAt(), coupon.getEndsAt(), coupon.getTotal() - coupon.getClaimed(), claimed);
    }

    private static CouponClaimView toClaimView(CouponClaim claim, Coupon coupon) {
        return new CouponClaimView(claim.getId(), coupon.getId(), coupon.getCode(), coupon.getName(),
                coupon.getType().name(), coupon.getValue(), coupon.getMinSpendMinor(),
                coupon.getMaxDiscountMinor(), claim.getStatus().name(), claim.getCreatedAt(),
                claim.getUsedAt());
    }

    private Coupon requireActiveCoupon(String code, Instant now) {
        if (code == null || code.isBlank()) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_NOT_FOUND, "coupon code is required");
        }
        Coupon coupon = coupons.findByCode(code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new BizException(MarketingErrorCode.MARKETING_COUPON_NOT_FOUND,
                        "coupon not found"));
        if (!coupon.isActive(now)) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_INACTIVE, "coupon is not active");
        }
        return coupon;
    }

    private static BannerView toBannerView(Banner banner) {
        return new BannerView(banner.getId(), banner.getTitle(), banner.getImageUrl(), banner.getLinkType(),
                banner.getLinkValue(), banner.getSort());
    }

    private static FloorView toFloorView(HomeFloor floor) {
        return new FloorView(floor.getId(), floor.getCode(), floor.getTitle(), floor.getSubtitle(),
                floor.getFloorType(), floor.getConfig(), floor.getSort());
    }

    private static MarketingAdminView toAdminView(Coupon coupon) {
        return new MarketingAdminView(coupon.getId(), coupon.getCode(), coupon.getName(),
                coupon.getType().name(), coupon.getValue(), coupon.getMinSpendMinor(),
                coupon.getMaxDiscountMinor(), coupon.getTotal(), coupon.getClaimed(),
                coupon.getPerUserLimit(), coupon.getMerchantId(), coupon.getCategoryId(),
                coupon.getStartsAt(), coupon.getEndsAt(), coupon.getStatus().name());
    }

    private static boolean within(Instant startsAt, Instant endsAt, Instant now) {
        return (startsAt == null || !now.isBefore(startsAt)) && (endsAt == null || now.isBefore(endsAt));
    }

    private static void validateWindow(Instant startsAt, Instant endsAt) {
        if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new BizException(MarketingErrorCode.MARKETING_TIME_INVALID, "endsAt must be after startsAt");
        }
    }

    private static CouponType parseCouponType(String type) {
        try {
            return CouponType.valueOf(type.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(MarketingErrorCode.MARKETING_COUPON_INVALID, "unsupported coupon type");
        }
    }

    private static CouponClaimStatus parseClaimStatus(String status) {
        try {
            return CouponClaimStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported claim status");
        }
    }

    private static void requireUser(UUID userId) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
