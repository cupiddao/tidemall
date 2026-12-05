import type { ApiEnvelope } from "@tidemall/shared";

const BASE = import.meta.env.VITE_API_BASE_URL ?? "/api/merchant/v1";
const TOKEN_KEY = "tidemall.merchant.accessToken";
const REFRESH_TOKEN_KEY = "tidemall.merchant.refreshToken";
const EXPIRES_AT_KEY = "tidemall.merchant.sessionExpiresAt";

export class MerchantApiError extends Error {
  constructor(
    readonly code: string,
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

let refreshInFlight: Promise<string | null> | null = null;

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

function getRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_TOKEN_KEY);
}

function getExpiresAt(): number | null {
  const raw = localStorage.getItem(EXPIRES_AT_KEY);
  if (!raw) return null;
  const value = Number(raw);
  return Number.isFinite(value) ? value : null;
}

function notify(): void {
  window.dispatchEvent(new Event("tidemall:merchant"));
}

export function saveToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
  notify();
}

export function saveSession(session: Session): void {
  localStorage.setItem(TOKEN_KEY, session.accessToken);
  localStorage.setItem(REFRESH_TOKEN_KEY, session.refreshToken);
  localStorage.setItem(EXPIRES_AT_KEY, String(Date.now() + session.expiresInSeconds * 1000));
  notify();
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(REFRESH_TOKEN_KEY);
  localStorage.removeItem(EXPIRES_AT_KEY);
  notify();
}

interface ParsedEnvelope<T> {
  code: string;
  message: string | null;
  data: T;
  traceId: string | null;
}

/** 读取响应体：非 JSON（网关 413 / HTML 错误页 / 空响应）也要保留可读信息，避免静默失败。 */
async function parseEnvelope<T>(response: Response): Promise<ParsedEnvelope<T>> {
  const text = await response.text();
  if (text.trim().length > 0) {
    try {
      const parsed = JSON.parse(text) as ApiEnvelope<T>;
      return {
        code: parsed.code,
        message: parsed.message ?? null,
        data: parsed.data,
        traceId: parsed.traceId ?? null,
      };
    } catch {
      const isHtml = /^\s*</.test(text);
      return {
        code: `HTTP_${response.status}`,
        message: isHtml
          ? `${response.statusText || "request failed"} (HTTP ${response.status})`
          : text.slice(0, 500),
        data: undefined as unknown as T,
        traceId: null,
      };
    }
  }
  return {
    code: `HTTP_${response.status}`,
    message: response.statusText || `request failed (HTTP ${response.status})`,
    data: undefined as unknown as T,
    traceId: null,
  };
}

async function doRefresh(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    clearToken();
    return null;
  }
  try {
    const response = await fetch(`${BASE}/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken, deviceId: "merchant-console" }),
    });
    const payload = (await response.json()) as { code: string; data?: Session };
    if (!response.ok || payload.code !== "OK" || !payload.data) {
      clearToken();
      return null;
    }
    saveSession(payload.data);
    return payload.data.accessToken;
  } catch {
    clearToken();
    return null;
  }
}

function refreshAccessToken(): Promise<string | null> {
  if (!refreshInFlight) {
    refreshInFlight = doRefresh().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

async function fetchWithAuth(path: string, init: RequestInit = {}, merchantId?: string,
                             retry = true): Promise<Response> {
  const expiresAt = getExpiresAt();
  if (retry && !path.startsWith("/auth/") && expiresAt !== null && expiresAt - Date.now() < 30_000) {
    await refreshAccessToken();
  }
  const token = getToken();
  const response = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      // FormData 的 Content-Type（含 boundary）交给浏览器生成，手工覆盖会导致后端解析失败
      ...(init.body instanceof FormData ? {} : { "Content-Type": "application/json" }),
      ...(token ? { Authorization: "Bearer " + token } : {}),
      ...(merchantId ? { "X-Merchant-Id": merchantId } : {}),
      ...init.headers,
    },
  });
  if (response.status === 401 && retry && !path.startsWith("/auth/")) {
    const nextToken = await refreshAccessToken();
    if (nextToken) {
      return fetchWithAuth(path, init, merchantId, false);
    }
  }
  return response;
}

async function request<T>(path: string, init: RequestInit = {}, merchantId?: string): Promise<T> {
  const response = await fetchWithAuth(path, init, merchantId);
  const body = await parseEnvelope<T>(response);
  if (!response.ok || body.code !== "OK") {
    throw new MerchantApiError(
      body.code,
      body.message ?? `request failed (HTTP ${response.status})`,
      response.status,
    );
  }
  return body.data;
}

export interface Session {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  /** 账号密码登录的用户没有钱包，`wallet` 可能为 null。 */
  user: { id: string; wallet: string | null; nickname: string | null; roles: string[] };
}

export interface NonceResponse {
  nonce: string;
  message: string;
  expiresAt: string;
}

export interface MerchantView {
  id: string;
  ownerUserId: string;
  name: string;
  slug: string;
  status: string;
  commissionBps: number;
  payoutAddress: string;
  reviewNote: string | null;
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

/** 收货地址快照（下单时的 JSONB），后端未强制结构，因此保留未知字段。 */
export interface OrderAddressView {
  receiverName?: string;
  phone?: string;
  detail?: string;
  [key: string]: unknown;
}

/** `GET /orders/{orderNo}`（OrderApi.OrderView）。 */
export interface OrderDetailView {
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
  address: OrderAddressView | null;
  buyerNote: string | null;
  paymentDeadline: string;
  paidAt: string | null;
  createdAt: string;
  items: OrderItemView[];
}

/** `POST /orders/{orderNo}:ship` 返回的 FulfillmentApi.ShipmentView。 */
export interface ShipmentView {
  id: string;
  shipmentNo: string;
  orderId: string;
  merchantId: string;
  carrier: string;
  trackingNo: string;
  status: string;
  shippedAt: string | null;
  deliveredAt: string | null;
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

export interface RefundView {
  orderNo: string;
  orderKey: string;
  status: string;
  chainId: number;
  routerAddress: string;
  chainAmount: string;
  refundTxHash: string | null;
}

export interface BalanceView {
  merchantId: string;
  payoutAddress: string;
  pendingMinor: number;
  availableMinor: number;
  reservedMinor: number;
  withdrawableMinor: number;
  paidOutMinor: number;
  chainId: number;
  routerAddress: string;
}

export interface LedgerEntryView {
  id: string;
  orderId: string | null;
  entryType: string;
  amountMinor: number;
  status: string;
  availableAt: string | null;
  createdAt: string;
}

export interface PayoutView {
  id: string;
  payoutNo: string;
  merchantId: string;
  payoutAddress: string;
  amountMinor: number;
  status: string;
  chainId: number | null;
  txHash: string | null;
  submittedAt: string | null;
  confirmedAt: string | null;
  createdAt: string;
}

export interface PayoutAddressChangeView {
  id: string;
  merchantId: string;
  oldAddress: string;
  newAddress: string;
  changedBy: string;
  createdAt: string;
}

/** `PUT /merchants/mine/payout-address` 请求体（issuedAt 为 ISO_INSTANT）。 */
export interface PayoutAddressChangeInput {
  newAddress: string;
  chainId: number;
  issuedAt: string;
  signature: string;
}

export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  /** 后端 PageResult 仅序列化 items/page/size/total；由前端按 total 推导。 */
  hasNext?: boolean;
}

export function requestNonce(address: string, chainId: number): Promise<NonceResponse> {
  return request<NonceResponse>("/auth/nonce", {
    method: "POST",
    body: JSON.stringify({ address, chainId }),
  });
}

export function verifyLogin(address: string, chainId: number, signature: string, nonce: string): Promise<Session> {
  return request<Session>("/auth/verify", {
    method: "POST",
    body: JSON.stringify({ address, chainId, signature, nonce, deviceId: "merchant-console" }),
  });
}

/** 账号密码登录（匿名接口）；失败时 MerchantApiError 携带后端错误码与 message。 */
export function loginWithPassword(username: string, password: string, deviceId: string): Promise<Session> {
  return request<Session>("/auth/login", {
    method: "POST",
    body: JSON.stringify({ username, password, deviceId }),
  });
}

export function getMine(): Promise<MerchantView> {
  return request<MerchantView>("/merchants/mine");
}

export function changePayoutAddress(
  merchantId: string,
  input: PayoutAddressChangeInput,
): Promise<MerchantView> {
  return request<MerchantView>("/merchants/mine/payout-address", {
    method: "PUT",
    body: JSON.stringify(input),
  }, merchantId);
}

export function listPayoutAddressChanges(
  merchantId: string,
  page = 1,
  size = 10,
): Promise<PageResult<PayoutAddressChangeView>> {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  return request<PageResult<PayoutAddressChangeView>>(
    `/merchants/mine/payout-address-changes?${query.toString()}`,
    {},
    merchantId,
  );
}

export interface ListOrdersParams {
  page?: number;
  size?: number;
  /** 后端 `OrderStatus`；`ALL`/空表示不过滤。 */
  status?: string | null;
  /** 服务端订单号搜索：大小写不敏感包含匹配。 */
  orderNo?: string | null;
}

/** 服务端分页 + 状态筛选；后端 `status` 为空表示全部。 */
export function listOrders(
  merchantId: string,
  params: ListOrdersParams = {},
): Promise<PageResult<OrderSummary>> {
  const query = new URLSearchParams({
    page: String(params.page ?? 1),
    size: String(params.size ?? 20),
  });
  if (params.status && params.status !== "ALL") query.set("status", params.status);
  const orderNo = params.orderNo?.trim();
  if (orderNo) query.set("orderNo", orderNo);
  return request<PageResult<OrderSummary>>(`/orders?${query.toString()}`, {}, merchantId);
}

export function getOrderDetail(merchantId: string, orderNo: string): Promise<OrderDetailView> {
  return request<OrderDetailView>(`/orders/${encodeURIComponent(orderNo)}`, {}, merchantId);
}

/** 已发货返回 ShipmentView，未发货返回 null（200 + data:null）。 */
export function getOrderShipment(
  merchantId: string,
  orderNo: string,
): Promise<ShipmentView | null> {
  return request<ShipmentView | null>(
    `/orders/${encodeURIComponent(orderNo)}/shipment`,
    {},
    merchantId,
  );
}

export function shipOrder(
  merchantId: string,
  orderNo: string,
  carrier: string,
  trackingNo: string,
): Promise<ShipmentView> {
  return request<ShipmentView>(`/orders/${encodeURIComponent(orderNo)}:ship`, {
    method: "POST",
    body: JSON.stringify({ carrier, trackingNo }),
  }, merchantId);
}

export function listAfterSales(merchantId: string, status = "REQUESTED"): Promise<AfterSaleView[]> {
  return request<AfterSaleView[]>(`/aftersales?status=${encodeURIComponent(status)}`, {}, merchantId);
}

export function decideAfterSale(
  merchantId: string,
  aftersaleNo: string,
  approve: boolean,
  note?: string,
): Promise<{ afterSale: AfterSaleView; refund: RefundView | null }> {
  return request(`/aftersales/${encodeURIComponent(aftersaleNo)}:${approve ? "approve" : "reject"}`, {
    method: "POST",
    body: JSON.stringify({ note }),
  }, merchantId);
}

export function getBalance(merchantId: string): Promise<BalanceView> {
  return request<BalanceView>("/settlements", {}, merchantId);
}

export function listEntries(merchantId: string): Promise<PageResult<LedgerEntryView>> {
  return request<PageResult<LedgerEntryView>>("/settlements/entries?page=1&size=50", {}, merchantId);
}

export function listPayouts(merchantId: string): Promise<PageResult<PayoutView>> {
  return request<PageResult<PayoutView>>("/payouts?page=1&size=50", {}, merchantId);
}

export function requestPayout(merchantId: string, amountMinor: number): Promise<PayoutView> {
  return request<PayoutView>("/payouts", {
    method: "POST",
    body: JSON.stringify({ amountMinor }),
  }, merchantId);
}

export function submitPayout(merchantId: string, payoutNo: string, txHash: string): Promise<PayoutView> {
  return request<PayoutView>(`/payouts/${encodeURIComponent(payoutNo)}:submitted`, {
    method: "POST",
    body: JSON.stringify({ txHash }),
  }, merchantId);
}

export interface CategoryNode {
  id: string;
  parentId: string | null;
  name: string;
  iconUrl: string | null;
  sort: number;
  level: number;
  status: string;
  children: CategoryNode[];
}

export interface ProductSummary {
  id: string;
  merchantId: string;
  categoryId: string;
  title: string;
  subtitle: string | null;
  coverUrl: string | null;
  minPriceMinor: number;
  status: string;
  createdAt: string;
}

export interface SkuInput {
  id: string | null;
  skuCode: string;
  title: string;
  attrs: Record<string, unknown>;
  imageUrl: string | null;
  priceMinor: number;
  originalPriceMinor: number | null;
  initialStock: number | null;
}

export interface SkuView {
  id: string;
  skuCode: string;
  title: string;
  attrs: Record<string, unknown>;
  imageUrl: string | null;
  priceMinor: number;
  originalPriceMinor: number | null;
  status: string;
  available: number;
}

export interface ProductView {
  id: string;
  merchantId: string;
  categoryId: string;
  title: string;
  subtitle: string | null;
  description: string | null;
  coverUrl: string | null;
  status: string;
  attrs: Record<string, unknown>;
  rejectReason: string | null;
  skus: SkuView[];
  createdAt: string;
  updatedAt: string;
}

export interface StockView {
  skuId: string;
  available: number;
  reserved: number;
  updatedAt: string;
}

/** `POST /media` 返回体（StorageApi.StoredFile）。 */
export interface StoredFile {
  key: string;
  url: string;
}

/** 更新商品时提交的 SKU：只能修改已有 SKU（id 必填），不新增/删除。 */
export interface UpdateProductSkuInput {
  id: string;
  skuCode: string;
  title: string;
  attrs: Record<string, unknown>;
  imageUrl: string | null;
  priceMinor: number;
  originalPriceMinor: number | null;
  initialStock: null;
}

/** `PUT /products/{spuId}` 请求体，对齐 CatalogApi.UpdateProductCommand。 */
export interface UpdateProductPayload {
  categoryId: string | null;
  title: string;
  subtitle: string | null;
  description: string | null;
  coverUrl: string | null;
  attrs: Record<string, unknown>;
  skus: UpdateProductSkuInput[];
}

export function listCategories(): Promise<CategoryNode[]> {
  return request<CategoryNode[]>("/categories");
}

export function listProducts(merchantId: string, status?: string): Promise<PageResult<ProductSummary>> {
  const query = new URLSearchParams({ page: "1", size: "50" });
  if (status) query.set("status", status);
  return request<PageResult<ProductSummary>>(`/products?${query.toString()}`, {}, merchantId);
}

export function getProduct(merchantId: string, spuId: string): Promise<ProductView> {
  return request<ProductView>(`/products/${encodeURIComponent(spuId)}`, {}, merchantId);
}

export function createProduct(merchantId: string, body: Record<string, unknown>): Promise<ProductView> {
  return request<ProductView>("/products", { method: "POST", body: JSON.stringify(body) }, merchantId);
}

export function updateProduct(
  merchantId: string,
  spuId: string,
  body: UpdateProductPayload,
): Promise<ProductView> {
  return request<ProductView>(`/products/${encodeURIComponent(spuId)}`, {
    method: "PUT",
    body: JSON.stringify(body),
  }, merchantId);
}

/** 上传商品图片：multipart/form-data，字段名 `file`（见 MediaController）。 */
export function uploadMedia(merchantId: string, formData: FormData): Promise<StoredFile> {
  return request<StoredFile>("/media", { method: "POST", body: formData }, merchantId);
}

export function submitProduct(merchantId: string, spuId: string): Promise<ProductView> {
  return request<ProductView>(`/products/${encodeURIComponent(spuId)}:submit`, { method: "POST" }, merchantId);
}

export function takeOffSale(merchantId: string, spuId: string): Promise<ProductView> {
  return request<ProductView>(`/products/${encodeURIComponent(spuId)}:off-sale`, { method: "POST" }, merchantId);
}

export function setStock(merchantId: string, skuId: string, available: number): Promise<StockView> {
  return request<StockView>(`/skus/${encodeURIComponent(skuId)}/stock`, {
    method: "PUT",
    body: JSON.stringify({ available }),
  }, merchantId);
}
