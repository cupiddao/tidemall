package com.tidemall.order.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.Money;
import com.tidemall.common.core.PageResult;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.order.api.OrderErrorCode;
import com.tidemall.order.domain.Order;
import com.tidemall.order.domain.OrderAfterSale;
import com.tidemall.order.domain.OrderAfterSaleRepository;
import com.tidemall.order.domain.OrderItem;
import com.tidemall.order.domain.OrderItemRepository;
import com.tidemall.order.domain.OrderRepository;
import com.tidemall.order.domain.OrderStatus;
import com.tidemall.order.domain.OrderStatusHistory;
import com.tidemall.order.domain.OrderStatusHistoryRepository;
import com.tidemall.points.api.PointsPaymentApi;
import com.tidemall.pricing.api.PricingApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OrderService implements OrderApi {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_LINES = 50;
    private static final int MAX_EXPIRED_BATCH = 500;
    private static final int MAX_QUERY_RANGE_DAYS = 90;
    private static final java.time.Duration MAX_QUERY_RANGE = java.time.Duration.ofDays(MAX_QUERY_RANGE_DAYS);
    private static final Set<String> AFTERSALE_STATUSES = Set.of(
            OrderAfterSale.STATUS_REQUESTED, OrderAfterSale.STATUS_APPROVED,
            OrderAfterSale.STATUS_REJECTED, OrderAfterSale.STATUS_CLOSED);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ACTOR_BUYER = "BUYER";
    private static final String ACTOR_SYSTEM = "SYSTEM";
    private static final String ACTOR_MERCHANT = "MERCHANT";
    private static final String ACTOR_PLATFORM = "PLATFORM";
    private static final Set<OrderStatus> SETTLEMENT_STATUSES = EnumSet.of(
            OrderStatus.PAID, OrderStatus.FULFILLING, OrderStatus.SHIPPED, OrderStatus.COMPLETED,
            OrderStatus.AFTER_SALE, OrderStatus.REFUNDING, OrderStatus.REFUNDED);

    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderStatusHistoryRepository history;
    private final OrderAfterSaleRepository afterSales;
    private final PricingApi pricingApi;
    private final InventoryApi inventoryApi;
    private final MarketingApi marketingApi;
    private final OrderProperties properties;
    private final PointsPaymentApi pointsPaymentApi;

    public OrderService(OrderRepository orders, OrderItemRepository orderItems,
                        OrderStatusHistoryRepository history, OrderAfterSaleRepository afterSales,
                        PricingApi pricingApi, InventoryApi inventoryApi, MarketingApi marketingApi,
                        OrderProperties properties, PointsPaymentApi pointsPaymentApi) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.history = history;
        this.afterSales = afterSales;
        this.pricingApi = pricingApi;
        this.inventoryApi = inventoryApi;
        this.marketingApi = marketingApi;
        this.properties = properties;
        this.pointsPaymentApi = pointsPaymentApi;
    }

    @Override
    @Transactional
    public OrderView create(UUID buyerId, CreateOrderCommand command, String idempotencyKey) {
        if (!properties.isEnabled()) {
            throw new BizException(OrderErrorCode.ORDER_UNAVAILABLE, "ordering is temporarily degraded");
        }
        requireBuyer(buyerId);
        String key = requireIdempotencyKey(idempotencyKey);
        var existing = orders.findByBuyerIdAndIdempotencyKey(buyerId, key);
        if (existing.isPresent()) {
            Order order = existing.get();
            return toView(order, orderItems.findByOrderId(order.getId()));
        }
        if (command == null || command.items() == null || command.items().isEmpty()) {
            throw new BizException(OrderErrorCode.ORDER_ITEMS_EMPTY, "at least one order item is required");
        }
        if (command.items().size() > MAX_LINES) {
            throw new BizException(OrderErrorCode.ORDER_ITEM_INVALID, "too many order lines");
        }
        Set<UUID> seen = new HashSet<>();
        List<PricingApi.QuoteLine> lines = new ArrayList<>(command.items().size());
        for (OrderLine line : command.items()) {
            if (line == null || line.skuId() == null || line.qty() < 1 || line.qty() > 99) {
                throw new BizException(OrderErrorCode.ORDER_ITEM_INVALID, "invalid skuId or qty");
            }
            if (!seen.add(line.skuId())) {
                throw new BizException(OrderErrorCode.ORDER_ITEM_INVALID, "duplicate sku in request");
            }
            lines.add(new PricingApi.QuoteLine(line.skuId(), line.qty()));
        }
        Map<String, Object> address = requireAddress(command.address());
        String note = trimToNull(command.buyerNote());

        PricingApi.Quote quote = pricingApi.quote(new PricingApi.QuoteCommand(lines));
        String couponCode = trimToNull(command.couponCode());
        long discount = quote.discountMinor();
        if (couponCode != null) {
            List<UUID> spuIds = quote.items().stream().map(PricingApi.QuoteItem::spuId).toList();
            MarketingApi.CouponApplication coupon = marketingApi.applyCoupon(buyerId, couponCode,
                    quote.subtotalMinor(), quote.merchantId(), spuIds);
            discount = Math.addExact(quote.discountMinor(), coupon.discountMinor());
            couponCode = coupon.code();
        }
        long total = Math.subtractExact(Math.addExact(quote.subtotalMinor(), quote.shippingMinor()), discount);
        int commissionBps = quote.items().isEmpty() ? 0 : quote.items().getFirst().commissionBps();
        long commissionMinor = discount > 0 ? Money.commission(total, commissionBps) : quote.commissionMinor();
        for (PricingApi.QuoteItem item : quote.items()) {
            inventoryApi.reserve(item.skuId(), item.qty());
            marketingApi.reserveFlash(item.skuId(), item.qty());
        }

        Instant now = Instant.now();
        Order order = Order.create(nextOrderNo(), key, buyerId, quote.merchantId(), quote.currency(),
                quote.subtotalMinor(), quote.shippingMinor(), discount, total,
                commissionMinor, address, note, now.plus(properties.getPaymentTtl()));
        orders.save(order);
        orders.flush();

        List<OrderItem> savedItems = new ArrayList<>(quote.items().size());
        for (PricingApi.QuoteItem quoteItem : quote.items()) {
            savedItems.add(orderItems.save(OrderItem.fromQuote(order.getId(), quoteItem)));
        }
        history.save(OrderStatusHistory.of(order.getId(), null, OrderStatus.AWAITING_PAYMENT.name(),
                ACTOR_BUYER, "order created"));
        if (couponCode != null) {
            marketingApi.redeemCoupon(buyerId, couponCode, order.getId());
        }
        return toView(order, savedItems);
    }

    @Override
    @Transactional
    public OrderView createPaidWithPoints(UUID buyerId, CreatePointsOrderCommand command,
                                          String idempotencyKey) {
        if (!properties.isEnabled()) {
            throw new BizException(OrderErrorCode.ORDER_UNAVAILABLE, "ordering is temporarily degraded");
        }
        requireBuyer(buyerId);
        String key = requireIdempotencyKey(idempotencyKey);
        var existing = orders.findByBuyerIdAndIdempotencyKey(buyerId, key);
        if (existing.isPresent()) {
            Order order = existing.get();
            return toView(order, orderItems.findByOrderId(order.getId()));
        }
        if (command == null || command.items() == null || command.items().isEmpty()) {
            throw new BizException(OrderErrorCode.ORDER_ITEMS_EMPTY, "at least one order item is required");
        }
        if (command.items().size() > MAX_LINES) {
            throw new BizException(OrderErrorCode.ORDER_ITEM_INVALID, "too many order lines");
        }
        Set<UUID> seen = new HashSet<>();
        List<PricingApi.QuoteLine> lines = new ArrayList<>(command.items().size());
        for (OrderLine line : command.items()) {
            if (line == null || line.skuId() == null || line.qty() < 1 || line.qty() > 99) {
                throw new BizException(OrderErrorCode.ORDER_ITEM_INVALID, "invalid skuId or qty");
            }
            if (!seen.add(line.skuId())) {
                throw new BizException(OrderErrorCode.ORDER_ITEM_INVALID, "duplicate sku in request");
            }
            lines.add(new PricingApi.QuoteLine(line.skuId(), line.qty()));
        }
        Map<String, Object> address = requireAddress(command.address());
        String note = trimToNull(command.buyerNote());
        PricingApi.Quote quote = pricingApi.quote(new PricingApi.QuoteCommand(lines));
        long total = Math.addExact(quote.subtotalMinor(), quote.shippingMinor());
        int commissionBps = quote.items().isEmpty() ? 0 : quote.items().getFirst().commissionBps();
        long commissionMinor = Money.commission(total, commissionBps);
        for (PricingApi.QuoteItem item : quote.items()) {
            inventoryApi.reserve(item.skuId(), item.qty());
            marketingApi.reserveFlash(item.skuId(), item.qty());
        }
        long pointsCost = pointsPaymentApi.pointsForUsdtMinor(total);
        Instant now = Instant.now();
        Order order = Order.createPaidWithPoints(nextOrderNo(), key, buyerId, quote.merchantId(),
                quote.currency(), quote.subtotalMinor(), quote.shippingMinor(), 0, total,
                commissionMinor, pointsCost, address, note, now);
        orders.save(order);
        orders.flush();
        List<OrderItem> savedItems = new ArrayList<>(quote.items().size());
        for (PricingApi.QuoteItem quoteItem : quote.items()) {
            savedItems.add(orderItems.save(OrderItem.fromQuote(order.getId(), quoteItem)));
        }
        history.save(OrderStatusHistory.of(order.getId(), null, OrderStatus.PAID.name(),
                ACTOR_BUYER, "order created and paid with points"));
        pointsPaymentApi.payOrder(buyerId, pointsCost, command.paymentPassword(), order.getId(),
                order.getOrderNo());
        return toView(order, savedItems);
    }

    @Override
    public OrderView get(UUID buyerId, String orderNo) {
        requireBuyer(buyerId);
        Order order = orders.findByOrderNoAndBuyerId(requireOrderNo(orderNo), buyerId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        return toView(order, orderItems.findByOrderId(order.getId()));
    }

    @Override
    public OrderView getForMerchant(UUID merchantId, String orderNo) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        Order order = orders.findByOrderNoAndMerchantId(requireOrderNo(orderNo), merchantId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        return toView(order, orderItems.findByOrderId(order.getId()));
    }

    @Override
    public OrderView getForAdmin(String orderNo) {
        Order order = orders.findByOrderNo(requireOrderNo(orderNo))
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        return toView(order, orderItems.findByOrderId(order.getId()));
    }

    @Override
    public List<StatusHistoryView> getStatusHistory(String orderNo) {
        Order order = orders.findByOrderNo(requireOrderNo(orderNo))
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        return history.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(OrderService::toStatusHistoryView)
                .toList();
    }

    @Override
    public PageResult<AdminOrderView> searchOrders(String status, String orderNo, UUID merchantId,
                                                   UUID buyerId, Instant createdFrom, Instant createdTo,
                                                   int page, int size) {
        validatePaging(page, size);
        validateTimeRange(createdFrom, createdTo);
        OrderStatus filter = parseStatus(status);
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Order> result = orders.search(trimToNull(orderNo), filter, merchantId, buyerId,
                createdFrom, createdTo, pageable);
        return new PageResult<>(result.getContent().stream().map(OrderService::toAdminOrderView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<AfterSaleAdminView> searchAfterSales(String status, int page, int size) {
        validatePaging(page, size);
        String filter = parseAfterSaleStatus(status);
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<OrderAfterSale> result = afterSales.search(filter, pageable);
        List<UUID> orderIds = result.getContent().stream().map(OrderAfterSale::getOrderId).toList();
        Map<UUID, Order> orderIndex = orderIds.isEmpty()
                ? Map.of()
                : orders.findAllByIds(orderIds).stream()
                        .collect(Collectors.toMap(Order::getId, order -> order));
        List<AfterSaleAdminView> items = result.getContent().stream()
                .map(afterSale -> {
                    Order order = orderIndex.get(afterSale.getOrderId());
                    return order == null ? null : toAfterSaleAdminView(order, afterSale);
                })
                .filter(java.util.Objects::nonNull)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Override
    public PageResult<OrderSummary> listBuyer(UUID buyerId, String status, int page, int size) {
        requireBuyer(buyerId);
        validatePaging(page, size);
        OrderStatus filter = parseStatus(status);
        PageRequest pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Order> result = filter == null
                ? orders.findByBuyerId(buyerId, pageable)
                : orders.findByBuyerIdAndStatus(buyerId, filter, pageable);
        return toPage(result, page, size);
    }

    @Override
    public PageResult<OrderSummary> listMerchant(UUID merchantId, String status, String orderNo,
                                                 int page, int size) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        validatePaging(page, size);
        OrderStatus filter = parseStatus(status);
        String orderNoFilter = normalizeOrderNoFilter(orderNo);
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Order> result = orders.searchForMerchant(merchantId, filter, orderNoFilter, pageable);
        return toPage(result, page, size);
    }

    @Override
    @Transactional
    public OrderView cancel(UUID buyerId, String orderNo) {
        requireBuyer(buyerId);
        Order order = orders.findByOrderNoAndBuyerId(requireOrderNo(orderNo), buyerId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        if (order.getStatus() == OrderStatus.CLOSED) {
            return toView(order, orderItems.findByOrderId(order.getId()));
        }
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            throw new BizException(OrderErrorCode.ORDER_NOT_CANCELLABLE,
                    "only orders awaiting payment can be cancelled");
        }
        List<OrderItem> items = orderItems.findByOrderId(order.getId());
        release(items);
        String from = order.getStatus().name();
        order.cancel(ACTOR_BUYER);
        history.save(OrderStatusHistory.of(order.getId(), from, order.getStatus().name(),
                ACTOR_BUYER, "cancelled by buyer"));
        orders.save(order);
        orders.flush();
        return toView(order, items);
    }

    @Override
    @Transactional
    public int closeExpired(int limit) {
        if (limit < 1 || limit > MAX_EXPIRED_BATCH) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "limit must be between 1 and " + MAX_EXPIRED_BATCH);
        }
        Instant now = Instant.now();
        List<Order> expired = orders.findByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(
                OrderStatus.AWAITING_PAYMENT, now, PageRequest.of(0, limit));
        for (Order order : expired) {
            List<OrderItem> items = orderItems.findByOrderId(order.getId());
            release(items);
            String from = order.getStatus().name();
            order.transition(OrderStatus.CLOSED, ACTOR_SYSTEM);
            history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.CLOSED.name(),
                    ACTOR_SYSTEM, "payment timeout"));
            orders.save(order);
        }
        orders.flush();
        return expired.size();
    }

    @Override
    @Transactional
    public AfterSaleView applyAfterSale(UUID buyerId, String orderNo, String reason) {
        requireBuyer(buyerId);
        String note = requireText(reason, "reason", 500);
        Order order = orders.findByOrderNoAndBuyerId(requireOrderNo(orderNo), buyerId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        if (order.getStatus() != OrderStatus.COMPLETED) {
            throw new BizException(OrderErrorCode.ORDER_AFTERSALE_NOT_ALLOWED,
                    "after-sale can only be requested for completed orders");
        }
        if (afterSales.existsByOrderId(order.getId())) {
            throw new BizException(OrderErrorCode.ORDER_AFTERSALE_EXISTS, "after-sale already requested");
        }
        OrderAfterSale afterSale = afterSales.save(OrderAfterSale.request(nextAfterSaleNo(),
                order.getId(), buyerId, note));
        String from = order.getStatus().name();
        order.transition(OrderStatus.AFTER_SALE, ACTOR_BUYER);
        history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.AFTER_SALE.name(),
                ACTOR_BUYER, note));
        orders.save(order);
        orders.flush();
        return new AfterSaleView(afterSale.getId(), afterSale.getAftersaleNo(), order.getOrderNo(),
                afterSale.getStatus(), afterSale.getReason(), afterSale.getCreatedAt(),
                afterSale.getDecidedAt(), afterSale.getDecisionNote());
    }

    @Override
    public AfterSaleView getAfterSale(UUID buyerId, String orderNo) {
        requireBuyer(buyerId);
        Order order = orders.findByOrderNoAndBuyerId(requireOrderNo(orderNo), buyerId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        OrderAfterSale afterSale = afterSales.findByOrderId(order.getId())
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_AFTERSALE_NOT_FOUND,
                        "after-sale not found"));
        return toAfterSaleView(order, afterSale);
    }

    @Override
    @Transactional
    public AfterSaleView decideAfterSale(String aftersaleNo, UUID reviewerId, UUID merchantId,
                                         boolean approve, String note) {
        if (reviewerId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "reviewerId is required");
        }
        OrderAfterSale afterSale = afterSales.findByAftersaleNo(requireText(aftersaleNo, "aftersaleNo", 64))
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_AFTERSALE_NOT_FOUND,
                        "after-sale not found"));
        Order order = orders.findById(afterSale.getOrderId())
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        if (merchantId != null && !merchantId.equals(order.getMerchantId())) {
            throw new BizException(OrderErrorCode.ORDER_AFTERSALE_NOT_FOUND, "after-sale not found");
        }
        if (order.getStatus() != OrderStatus.AFTER_SALE) {
            throw new BizException(OrderErrorCode.ORDER_AFTERSALE_STATE_INVALID,
                    "order is not in after-sale state");
        }
        String decisionNote = trimToNull(note);
        String actor = merchantId == null ? ACTOR_PLATFORM : ACTOR_MERCHANT;
        String from = order.getStatus().name();
        if (approve) {
            afterSale.approve(reviewerId, decisionNote);
            order.transition(OrderStatus.REFUNDING, actor);
            history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.REFUNDING.name(),
                    actor, decisionNote == null ? "after-sale approved" : decisionNote));
        } else {
            afterSale.reject(reviewerId, decisionNote);
            order.transition(OrderStatus.COMPLETED, actor);
            history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.COMPLETED.name(),
                    actor, decisionNote == null ? "after-sale rejected" : decisionNote));
        }
        afterSales.save(afterSale);
        orders.save(order);
        orders.flush();
        return toAfterSaleView(order, afterSale);
    }

    @Override
    @Transactional
    public AfterSaleView approveAfterSaleWithPoints(String aftersaleNo, UUID reviewerId, String note) {
        AfterSaleView decided = decideAfterSale(aftersaleNo, reviewerId, null, true, note);
        OrderAfterSale afterSale = afterSales.findByAftersaleNo(decided.aftersaleNo())
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_AFTERSALE_NOT_FOUND,
                        "after-sale not found"));
        Order order = orders.findById(afterSale.getOrderId())
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        pointsPaymentApi.refundOrder(order.getBuyerId(), order.getPointsCost(), order.getId(),
                order.getOrderNo());
        markRefunded(order.getId(), "POINTS");
        return decided;
    }

    @Override
    public List<AfterSaleView> listAfterSales(UUID merchantId, String status, int limit) {
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "limit must be between 1 and " + MAX_PAGE_SIZE);
        }
        String filter = status == null || status.isBlank()
                ? OrderAfterSale.STATUS_REQUESTED
                : status.trim().toUpperCase(Locale.ROOT);
        return afterSales.findByStatusOrderByCreatedAtAsc(filter, PageRequest.of(0, limit)).stream()
                .map(afterSale -> orders.findById(afterSale.getOrderId())
                        .filter(order -> merchantId == null || merchantId.equals(order.getMerchantId()))
                        .map(order -> toAfterSaleView(order, afterSale))
                        .orElse(null))
                .filter(view -> view != null)
                .toList();
    }

    @Override
    @Transactional
    public OrderView ship(UUID merchantId, String orderNo) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        Order order = orders.findByOrderNoAndMerchantId(requireOrderNo(orderNo), merchantId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        List<OrderItem> items = orderItems.findByOrderId(order.getId());
        if (order.getStatus() == OrderStatus.SHIPPED) {
            return toView(order, items);
        }
        if (order.getStatus() != OrderStatus.PAID) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE, "only paid orders can be shipped");
        }
        history.save(OrderStatusHistory.of(order.getId(), OrderStatus.PAID.name(),
                OrderStatus.FULFILLING.name(), ACTOR_MERCHANT, "merchant accepted order"));
        order.ship(ACTOR_MERCHANT);
        history.save(OrderStatusHistory.of(order.getId(), OrderStatus.FULFILLING.name(),
                OrderStatus.SHIPPED.name(), ACTOR_MERCHANT, "order shipped"));
        orders.save(order);
        orders.flush();
        return toView(order, items);
    }

    @Override
    @Transactional
    public OrderView confirmReceipt(UUID buyerId, String orderNo) {
        requireBuyer(buyerId);
        Order order = orders.findByOrderNoAndBuyerId(requireOrderNo(orderNo), buyerId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        List<OrderItem> items = orderItems.findByOrderId(order.getId());
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return toView(order, items);
        }
        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE, "only shipped orders can be confirmed");
        }
        String from = order.getStatus().name();
        order.complete(ACTOR_BUYER);
        history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.COMPLETED.name(),
                ACTOR_BUYER, "receipt confirmed"));
        orders.save(order);
        orders.flush();
        return toView(order, items);
    }

    @Override
    @Transactional
    public OrderView completeBySystem(UUID orderId) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        List<OrderItem> items = orderItems.findByOrderId(order.getId());
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return toView(order, items);
        }
        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE, "only shipped orders can be completed");
        }
        String from = order.getStatus().name();
        order.complete(ACTOR_SYSTEM);
        history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.COMPLETED.name(),
                ACTOR_SYSTEM, "auto completed after delivery window"));
        orders.save(order);
        orders.flush();
        return toView(order, items);
    }

    @Override
    @Transactional
    public OrderView markRefunded(UUID orderId, String txHash) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        List<OrderItem> items = orderItems.findByOrderId(order.getId());
        if (order.getStatus() == OrderStatus.REFUNDED) {
            return toView(order, items);
        }
        if (order.getStatus() != OrderStatus.REFUNDING) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE, "order is not refunding");
        }
        release(items);
        String from = order.getStatus().name();
        order.transition(OrderStatus.REFUNDED, "CHAIN");
        history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.REFUNDED.name(),
                "CHAIN", txHash));
        orders.save(order);
        orders.flush();
        return toView(order, items);
    }

    @Override
    public List<SettlementOrder> listSettlementOrders(UUID merchantId) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        return orders.findByMerchantIdAndStatusIn(merchantId, SETTLEMENT_STATUSES).stream()
                .map(OrderService::toSettlementOrder)
                .toList();
    }

    @Override
    public List<SettlementOrder> listSettlementOrders(int limit) {
        if (limit < 1 || limit > MAX_EXPIRED_BATCH) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "limit must be between 1 and " + MAX_EXPIRED_BATCH);
        }
        return orders.findByStatusIn(SETTLEMENT_STATUSES, PageRequest.of(0, limit)).stream()
                .map(OrderService::toSettlementOrder)
                .toList();
    }

    @Override
    public SettlementOrder getSettlementOrder(UUID orderId) {
        return orders.findById(orderId)
                .map(OrderService::toSettlementOrder)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
    }

    @Override
    public boolean hasAwaitingPaymentOrder(UUID merchantId) {
        return orders.existsByMerchantIdAndStatus(merchantId, OrderStatus.AWAITING_PAYMENT);
    }

    @Override
    public PaymentOrder getForPayment(String orderNo) {
        Order order = orders.findByOrderNo(requireOrderNo(orderNo))
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        List<OrderItem> items = orderItems.findByOrderId(order.getId());
        int commissionBps = items.isEmpty() ? 0 : items.getFirst().getCommissionBps();
        return new PaymentOrder(order.getId(), order.getOrderNo(), order.getBuyerId(), order.getMerchantId(),
                order.getStatus().name(), order.getTotalMinor(), order.getCurrency(), commissionBps,
                order.getPaymentDeadline());
    }

    @Override
    @Transactional
    public boolean markPaid(UUID orderId, String txHash) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
        if (order.getStatus() == OrderStatus.PAID) {
            return true;
        }
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            return false;
        }
        String from = order.getStatus().name();
        order.transition(OrderStatus.PAID, "CHAIN");
        history.save(OrderStatusHistory.of(order.getId(), from, OrderStatus.PAID.name(),
                "CHAIN", txHash));
        orders.save(order);
        orders.flush();
        return true;
    }

    @Override
    public String getStatus(UUID orderId) {
        return orders.findById(orderId)
                .map(order -> order.getStatus().name())
                .orElseThrow(() -> new BizException(OrderErrorCode.ORDER_NOT_FOUND, "order not found"));
    }

    private void release(List<OrderItem> items) {        for (OrderItem item : items) {
            inventoryApi.release(item.getSkuId(), item.getQty());
        }
    }

    private PageResult<OrderSummary> toPage(Page<Order> page, int pageNo, int size) {
        List<Order> content = page.getContent();
        List<UUID> ids = content.stream().map(Order::getId).toList();
        Map<UUID, Integer> counts = ids.isEmpty()
                ? Map.of()
                : orderItems.findByOrderIdIn(ids).stream()
                        .collect(Collectors.groupingBy(OrderItem::getOrderId,
                                Collectors.summingInt(OrderItem::getQty)));
        List<OrderSummary> items = content.stream()
                .map(order -> new OrderSummary(order.getId(), order.getOrderNo(), order.getMerchantId(),
                        order.getStatus().name(), order.getTotalMinor(), counts.getOrDefault(order.getId(), 0),
                        order.getPaymentDeadline(), order.getCreatedAt()))
                .toList();
        return new PageResult<>(items, pageNo, size, page.getTotalElements());
    }

    private OrderView toView(Order order, List<OrderItem> items) {
        return new OrderView(order.getId(), order.getOrderNo(), order.getBuyerId(), order.getMerchantId(),
                order.getStatus().name(), order.getCurrency(), order.getSubtotalMinor(), order.getShippingMinor(),
                order.getDiscountMinor(), order.getTotalMinor(), order.getCommissionMinor(),
                order.getAddressSnapshot(), order.getBuyerNote(), order.getPaymentDeadline(),
                order.getPaidAt(), order.getCreatedAt(), items.stream().map(OrderService::toItemView).toList());
    }

    private static AfterSaleView toAfterSaleView(Order order, OrderAfterSale afterSale) {
        return new AfterSaleView(afterSale.getId(), afterSale.getAftersaleNo(), order.getOrderNo(),
                afterSale.getStatus(), afterSale.getReason(), afterSale.getCreatedAt(),
                afterSale.getDecidedAt(), afterSale.getDecisionNote());
    }

    private static AdminOrderView toAdminOrderView(Order order) {
        return new AdminOrderView(order.getId(), order.getOrderNo(), order.getBuyerId(), order.getMerchantId(),
                order.getStatus().name(), order.getCurrency(), order.getTotalMinor(), order.getCommissionMinor(),
                order.getPaymentDeadline(), order.getPaidAt(), order.getCompletedAt(), order.getCreatedAt());
    }

    private static StatusHistoryView toStatusHistoryView(OrderStatusHistory entry) {
        return new StatusHistoryView(entry.getOrderId(), entry.getFromStatus(), entry.getToStatus(),
                entry.getActor(), entry.getReason(), entry.getCreatedAt());
    }

    private static AfterSaleAdminView toAfterSaleAdminView(Order order, OrderAfterSale afterSale) {
        return new AfterSaleAdminView(afterSale.getId(), afterSale.getAftersaleNo(), order.getOrderNo(),
                order.getId(), order.getMerchantId(), order.getBuyerId(), order.getStatus().name(),
                order.getTotalMinor(), afterSale.getStatus(), afterSale.getReason(), afterSale.getCreatedAt(),
                afterSale.getDecidedBy(), afterSale.getDecidedAt(), afterSale.getDecisionNote());
    }

    private static SettlementOrder toSettlementOrder(Order order) {
        return new SettlementOrder(order.getId(), order.getOrderNo(), order.getMerchantId(),
                order.getStatus().name(), order.getTotalMinor(), order.getCommissionMinor(),
                order.getPaidAt(), order.getCompletedAt());
    }

    private static OrderItemView toItemView(OrderItem item) {
        return new OrderItemView(item.getId(), item.getSpuId(), item.getSkuId(), item.getSpuTitle(),
                item.getSkuTitle(), item.getSkuAttrs(), item.getImageUrl(), item.getUnitPriceMinor(),
                item.getQty(), item.getAmountMinor(), item.getCommissionBps(), item.getCommissionMinor());
    }

    private static Map<String, Object> requireAddress(Map<String, Object> address) {
        if (address == null) {
            throw new BizException(OrderErrorCode.ORDER_ADDRESS_INVALID, "address is required");
        }
        for (String key : List.of("receiverName", "phone", "detail")) {
            Object value = address.get(key);
            if (!(value instanceof String text) || text.isBlank()) {
                throw new BizException(OrderErrorCode.ORDER_ADDRESS_INVALID, key + " is required");
            }
        }
        return new HashMap<>(address);
    }

    private static String requireIdempotencyKey(String value) {
        if (value == null || value.isBlank()) {
            throw new BizException(OrderErrorCode.ORDER_IDEMPOTENCY_KEY_REQUIRED,
                    "Idempotency-Key header is required");
        }
        String key = value.trim();
        if (key.length() > 64) {
            throw new BizException(OrderErrorCode.ORDER_IDEMPOTENCY_KEY_REQUIRED,
                    "Idempotency-Key must not exceed 64 chars");
        }
        return key;
    }

    private static String requireOrderNo(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "orderNo is required");
        }
        return orderNo.trim();
    }

    private static String normalizeOrderNoFilter(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            return null;
        }
        String trimmed = orderNo.trim();
        if (trimmed.length() > 64) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "orderNo is too long");
        }
        return trimmed;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is too long");
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static OrderStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported order status");
        }
    }

    private static void validatePaging(int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "page must be >= 1 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private static void validateTimeRange(Instant from, Instant to) {
        if (from == null || to == null) {
            return;
        }
        if (from.isAfter(to)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "createdFrom must not be after createdTo");
        }
        if (from.plus(MAX_QUERY_RANGE).isBefore(to)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "createdFrom/createdTo range must not exceed " + MAX_QUERY_RANGE_DAYS + " days");
        }
    }

    private static String parseAfterSaleStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!AFTERSALE_STATUSES.contains(normalized)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported after-sale status");
        }
        return normalized;
    }

    private static void requireBuyer(UUID buyerId) {
        if (buyerId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "buyerId is required");
        }
    }

    private static String nextOrderNo() {
        return "TM" + Instant.now().getEpochSecond() + randomSuffix();
    }

    private static String nextAfterSaleNo() {
        return "AS" + Instant.now().getEpochSecond() + randomSuffix();
    }

    private static String randomSuffix() {
        return String.format("%06X", RANDOM.nextInt(0x1000000));
    }
}
