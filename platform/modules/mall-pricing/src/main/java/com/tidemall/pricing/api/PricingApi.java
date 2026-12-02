package com.tidemall.pricing.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface PricingApi {

    Quote quote(QuoteCommand command);

    record QuoteCommand(@Valid List<QuoteLine> items) {
    }

    record QuoteLine(@NotNull UUID skuId, @Min(1) int qty) {
    }

    record QuoteItem(UUID skuId,
                     UUID spuId,
                     UUID merchantId,
                     String spuTitle,
                     String skuTitle,
                     Map<String, Object> skuAttrs,
                     String imageUrl,
                     long unitPriceMinor,
                     int qty,
                     long amountMinor,
                     int commissionBps,
                     long commissionMinor) {
    }

    record Quote(UUID merchantId,
                 String currency,
                 long subtotalMinor,
                 long shippingMinor,
                 long discountMinor,
                 long totalMinor,
                 long commissionMinor,
                 List<QuoteItem> items) {
    }
}
