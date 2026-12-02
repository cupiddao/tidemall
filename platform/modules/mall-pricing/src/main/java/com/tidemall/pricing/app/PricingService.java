package com.tidemall.pricing.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.pricing.api.PricingApi;
import com.tidemall.pricing.api.PricingErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class PricingService implements PricingApi {

    public static final String USDT = "USDT";
    private static final int MAX_LINES = 50;
    private static final int MAX_QTY = 99;

    private final CatalogApi catalogApi;
    private final MerchantApi merchantApi;
    private final MarketingApi marketingApi;

    public PricingService(CatalogApi catalogApi, MerchantApi merchantApi, MarketingApi marketingApi) {
        this.catalogApi = catalogApi;
        this.merchantApi = merchantApi;
        this.marketingApi = marketingApi;
    }

    @Override
    public Quote quote(QuoteCommand command) {
        if (command == null || command.items() == null || command.items().isEmpty()) {
            throw new BizException(PricingErrorCode.PRICING_ITEMS_EMPTY, "at least one item is required");
        }
        if (command.items().size() > MAX_LINES) {
            throw new BizException(PricingErrorCode.PRICING_ITEM_INVALID, "too many order lines");
        }

        Set<UUID> seen = new HashSet<>();
        List<QuoteItem> items = new ArrayList<>();
        UUID merchantId = null;
        int commissionBps = 0;
        long subtotal = 0;
        long commissionTotal = 0;

        for (QuoteLine line : command.items()) {
            if (line == null || line.skuId() == null || line.qty() < 1 || line.qty() > MAX_QTY) {
                throw new BizException(PricingErrorCode.PRICING_ITEM_INVALID, "invalid skuId or qty");
            }
            if (!seen.add(line.skuId())) {
                throw new BizException(PricingErrorCode.PRICING_ITEM_INVALID, "duplicate sku in request");
            }
            CatalogApi.SkuSnapshot sku = catalogApi.getSkuSnapshot(line.skuId());
            if (!"ON_SALE".equals(sku.spuStatus()) || !"ACTIVE".equals(sku.skuStatus())) {
                throw new BizException(PricingErrorCode.PRICING_SKU_UNAVAILABLE,
                        "sku is not available: " + sku.spuTitle());
            }
            if (merchantId == null) {
                merchantId = sku.merchantId();
                MerchantApi.MerchantView merchant = merchantApi.get(merchantId);
                if (!"ACTIVE".equals(merchant.status())) {
                    throw new BizException(PricingErrorCode.PRICING_MERCHANT_INACTIVE, "merchant is not active");
                }
                commissionBps = merchant.commissionBps();
            } else if (!merchantId.equals(sku.merchantId())) {
                throw new BizException(PricingErrorCode.PRICING_MULTI_MERCHANT,
                        "one order can only contain items from one merchant");
            }

            long unitPrice = marketingApi.flashPrice(sku.skuId()).orElse(sku.priceMinor());
            long amount;
            long commission;
            try {
                amount = Math.multiplyExact(unitPrice, (long) line.qty());
                commission = Math.multiplyExact(amount, (long) commissionBps) / 10_000L;
                subtotal = Math.addExact(subtotal, amount);
                commissionTotal = Math.addExact(commissionTotal, commission);
            } catch (ArithmeticException ex) {
                throw new BizException(PricingErrorCode.PRICING_AMOUNT_OVERFLOW, "amount is too large");
            }
            items.add(new QuoteItem(sku.skuId(), sku.spuId(), sku.merchantId(), sku.spuTitle(), sku.skuTitle(),
                    sku.skuAttrs(), sku.imageUrl(), unitPrice, line.qty(), amount, commissionBps, commission));
        }

        return new Quote(merchantId, USDT, subtotal, 0, 0, subtotal, commissionTotal, List.copyOf(items));
    }
}
