import { api } from "./api";

export interface CartItemView {
  id: string;
  skuId: string;
  spuId: string | null;
  merchantId: string | null;
  spuTitle: string | null;
  skuTitle: string | null;
  skuAttrs: Record<string, unknown>;
  imageUrl: string | null;
  priceMinor: number;
  qty: number;
  selected: boolean;
  available: boolean;
  unavailableReason: string | null;
  amountMinor: number;
}

export interface CartView {
  buyerId: string;
  items: CartItemView[];
  selectedSubtotalMinor: number;
  totalQuantity: number;
}

export interface QuoteItem {
  skuId: string;
  spuId: string;
  merchantId: string;
  spuTitle: string;
  skuTitle: string;
  skuAttrs: Record<string, unknown>;
  imageUrl: string | null;
  unitPriceMinor: number;
  qty: number;
  amountMinor: number;
  commissionBps: number;
  commissionMinor: number;
}

export interface Quote {
  merchantId: string;
  currency: string;
  subtotalMinor: number;
  shippingMinor: number;
  discountMinor: number;
  totalMinor: number;
  commissionMinor: number;
  items: QuoteItem[];
}

export interface OrderItemView {
  id: string;
  spuId: string;
  skuId: string;
  spuTitle: string;
  skuTitle: string;
  skuAttrs: Record<string, unknown>;
  imageUrl: string | null;
  unitPriceMinor: number;
  qty: number;
  amountMinor: number;
  commissionBps: number;
  commissionMinor: number;
}

export interface OrderView {
  id: string;
  orderNo: string;
  buyerId: string;
  merchantId: string;
  status: string;
  currency: string;
  subtotalMinor: number;
  shippingMinor: number;
  discountMinor: number;
  totalMinor: number;
  commissionMinor: number;
  address: Record<string, unknown>;
  buyerNote: string | null;
  paymentDeadline: string;
  paidAt: string | null;
  createdAt: string;
  items: OrderItemView[];
}

export interface OrderSummary {
  id: string;
  orderNo: string;
  merchantId: string;
  status: string;
  totalMinor: number;
  itemCount: number;
  paymentDeadline: string;
  createdAt: string;
}

export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  hasNext: boolean;
}

export interface OrderLine {
  skuId: string;
  qty: number;
}

export interface Address {
  receiverName: string;
  phone: string;
  detail: string;
}

/**
 * Where the checkout lines came from. The distinction matters after a
 * successful order: a cart checkout must only deduct the ordered quantity,
 * while "buy now" must leave the cart completely untouched.
 */
export type CheckoutSource = "cart" | "buyNow";

/** One cart mutation needed to reconcile the cart with a placed order. */
export type CartCleanupStep =
  | { action: "remove"; itemId: string }
  | { action: "setQty"; itemId: string; qty: number };

export interface CartCleanupDeps {
  removeItem?: (itemId: string) => Promise<CartView>;
  updateQty?: (itemId: string, qty: number) => Promise<CartView>;
}

/** Generates a UUID v4 (falls back to a random string when `crypto.randomUUID` is missing). */
export function newIdempotencyKey(): string {
  const cryptoApi = globalThis.crypto;
  if (cryptoApi && typeof cryptoApi.randomUUID === "function") {
    return cryptoApi.randomUUID();
  }
  return `local-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`;
}

export function getCart(): Promise<CartView> {
  return api.get<CartView>("/cart");
}

export function addToCart(skuId: string, qty = 1): Promise<CartView> {
  return api.post<CartView>("/cart", { skuId, qty });
}

export function updateCartQty(itemId: string, qty: number): Promise<CartView> {
  return api.put<CartView>(`/cart/items/${itemId}`, { qty });
}

export function removeCartItem(itemId: string): Promise<CartView> {
  return api.delete<CartView>(`/cart/items/${itemId}`);
}

export function selectCartItem(itemId: string, selected: boolean): Promise<CartView> {
  return api.put<CartView>(`/cart/items/${itemId}/selected`, { selected });
}

export function quoteOrder(lines: OrderLine[]): Promise<Quote> {
  return api.post<Quote>("/checkout/quote", { items: lines });
}

/**
 * POST /orders.
 *
 * `idempotencyKey` is optional so existing call sites keep working; when it is
 * omitted a fresh key is generated. Callers that must survive retries (the
 * checkout page) should pass a key they own and reuse it until the order
 * content changes or the order is confirmed.
 */
export function createOrder(
  lines: OrderLine[],
  address: Address,
  buyerNote?: string,
  couponCode?: string,
  idempotencyKey?: string,
): Promise<OrderView> {
  return api.post<OrderView>(
    "/orders",
    { items: lines, address, buyerNote, couponCode },
    idempotencyKey ?? newIdempotencyKey(),
  );
}

/**
 * Computes the cart mutations required after an order was created.
 *
 * Only the ordered quantity is deducted from the matching cart row: ordering
 * 2 of a SKU that sits 3 times in the cart leaves 1, and only a full consume
 * removes the row. Rows for SKUs that were not part of the order are ignored,
 * so a "buy now" can never wipe an unrelated cart line.
 */
export function planCartCleanup(
  cart: CartView | null | undefined,
  lines: OrderLine[],
): CartCleanupStep[] {
  if (!cart?.items.length || !lines.length) return [];

  const outstanding = new Map<string, number>();
  for (const line of lines) {
    const qty = Math.trunc(line.qty);
    if (!line.skuId || !Number.isFinite(qty) || qty <= 0) continue;
    outstanding.set(line.skuId, (outstanding.get(line.skuId) ?? 0) + qty);
  }
  if (!outstanding.size) return [];

  const steps: CartCleanupStep[] = [];
  for (const item of cart.items) {
    const ordered = outstanding.get(item.skuId) ?? 0;
    if (ordered <= 0) continue;
    const consumed = Math.min(ordered, item.qty);
    const left = item.qty - consumed;
    if (left > 0) {
      steps.push({ action: "setQty", itemId: item.id, qty: left });
      outstanding.set(item.skuId, 0);
    } else {
      steps.push({ action: "remove", itemId: item.id });
      outstanding.set(item.skuId, ordered - consumed);
    }
  }
  return steps;
}

/**
 * Cart cleanup after a successful order. "Buy now" deliberately produces no
 * steps: the product page purchase flow must never mutate the cart.
 */
export function cartCleanupFor(
  source: CheckoutSource,
  cart: CartView | null | undefined,
  lines: OrderLine[],
): CartCleanupStep[] {
  if (source !== "cart") return [];
  return planCartCleanup(cart, lines);
}

/**
 * Applies cleanup steps best-effort. The order already exists server-side, so a
 * failing cart call must never surface as a failed order; callers invalidate the
 * cart query afterwards to resync.
 */
export async function applyCartCleanup(
  steps: CartCleanupStep[],
  deps: CartCleanupDeps = {},
): Promise<CartView | null> {
  const removeItem = deps.removeItem ?? removeCartItem;
  const updateQty = deps.updateQty ?? updateCartQty;
  let latest: CartView | null = null;
  for (const step of steps) {
    try {
      latest = step.action === "remove"
        ? await removeItem(step.itemId)
        : await updateQty(step.itemId, step.qty);
    } catch {
      // Keep going: a stale cart row is recoverable, a duplicate order is not.
    }
  }
  return latest;
}

export function listOrders(status?: string, page = 1, size = 20): Promise<PageResult<OrderSummary>> {
  const search = new URLSearchParams({ page: String(page), size: String(size) });
  if (status) search.set("status", status);
  return api.get<PageResult<OrderSummary>>(`/orders?${search.toString()}`);
}

export function getOrder(orderNo: string): Promise<OrderView> {
  return api.get<OrderView>(`/orders/${encodeURIComponent(orderNo)}`);
}

export function cancelOrder(orderNo: string): Promise<OrderView> {
  return api.post<OrderView>(`/orders/${encodeURIComponent(orderNo)}:cancel`);
}

export function applyAfterSale(orderNo: string, reason: string): Promise<AfterSaleView> {
  return api.post<AfterSaleView>("/aftersales", { orderNo, reason });
}

export function getAfterSale(orderNo: string): Promise<AfterSaleView> {
  return api.get<AfterSaleView>(`/aftersales/orders/${encodeURIComponent(orderNo)}`);
}

export function confirmReceipt(orderNo: string): Promise<OrderView> {
  return api.post<OrderView>(`/orders/${encodeURIComponent(orderNo)}:confirm`);
}

export function getShipment(orderNo: string): Promise<ShipmentView> {
  return api.get<ShipmentView>(`/orders/${encodeURIComponent(orderNo)}/shipment`);
}

export interface AfterSaleView {
  id: string;
  aftersaleNo: string;
  orderNo: string;
  status: string;
  reason: string;
  createdAt: string;
  decidedAt: string | null;
  decisionNote: string | null;
}

export interface ShipmentView {
  id: string;
  shipmentNo: string;
  orderId: string;
  merchantId: string;
  carrier: string;
  trackingNo: string;
  status: string;
  shippedAt: string;
  deliveredAt: string | null;
}
