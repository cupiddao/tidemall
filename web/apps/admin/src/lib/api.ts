import type { ApiEnvelope } from "@tidemall/shared";
import type { MinorValue } from "./format";
import { saveRoles } from "./permission";

const BASE = import.meta.env.VITE_API_BASE_URL ?? "/api/admin/v1";
const TOKEN_KEY = "tidemall.admin.accessToken";
const REFRESH_TOKEN_KEY = "tidemall.admin.refreshToken";
const EXPIRES_AT_KEY = "tidemall.admin.sessionExpiresAt";

export class AdminApiError extends Error {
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
  window.dispatchEvent(new Event("tidemall:admin"));
}

export function saveToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
  notify();
}

export function saveSession(session: Session): void {
  localStorage.setItem(TOKEN_KEY, session.accessToken);
  localStorage.setItem(REFRESH_TOKEN_KEY, session.refreshToken);
  localStorage.setItem(EXPIRES_AT_KEY, String(Date.now() + session.expiresInSeconds * 1000));
  saveRoles(session.user.roles);
  if (session.mustChangePassword) {
    localStorage.setItem(MUST_CHANGE_KEY, "1");
  } else {
    localStorage.removeItem(MUST_CHANGE_KEY);
  }
  notify();
}

/** 退出登录前通知后端吊销 refresh token（best-effort，不阻塞本地清理）。 */
export async function revokeSession(): Promise<void> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return;
  try {
    await fetch(`${BASE}/auth/logout`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });
  } catch {
    // 网络失败也继续清理本地会话
  }
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(REFRESH_TOKEN_KEY);
  localStorage.removeItem(EXPIRES_AT_KEY);
  localStorage.removeItem(MUST_CHANGE_KEY);
  notify();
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
      body: JSON.stringify({ refreshToken, deviceId: "admin-console" }),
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

async function fetchWithAuth(path: string, init: RequestInit = {}, retry = true): Promise<Response> {
  const expiresAt = getExpiresAt();
  if (retry && !path.startsWith("/auth/") && expiresAt !== null && expiresAt - Date.now() < 30_000) {
    await refreshAccessToken();
  }
  const token = getToken();
  const response = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      ...(token ? { Authorization: "Bearer " + token } : {}),
      ...init.headers,
    },
  });
  if (response.status === 401 && retry && !path.startsWith("/auth/")) {
    const nextToken = await refreshAccessToken();
    if (nextToken) {
      return fetchWithAuth(path, init, false);
    }
  }
  return response;
}

async function downloadCsv(path: string, filename: string): Promise<void> {
  const response = await fetchWithAuth(path);
  if (!response.ok) {
    throw new AdminApiError("EXPORT_FAILED", "导出失败", response.status);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = filename;
  anchor.click();
  URL.revokeObjectURL(url);
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetchWithAuth(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(init.headers ?? {}),
    },
  });
  const body = (await response.json()) as ApiEnvelope<T>;
  if (!response.ok || body.code !== "OK") {
    throw new AdminApiError(body.code, body.message ?? "request failed", response.status);
  }
  return body.data;
}

export interface Session {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  /** 账号密码登录的用户没有钱包，`wallet` 可能为 null。 */
  user: { id: string; wallet: string | null; nickname: string | null; roles: string[] };
  /** 后台重置密码/强制改密后为 true，进入控制台前必须先改密码。 */
  mustChangePassword?: boolean;
}

const MUST_CHANGE_KEY = "tidemall.admin.mustChangePassword";

export function isPasswordChangeRequired(): boolean {
  return localStorage.getItem(MUST_CHANGE_KEY) === "1";
}

export function clearPasswordChangeFlag(): void {
  localStorage.removeItem(MUST_CHANGE_KEY);
  notify();
}

export interface NonceResponse {
  nonce: string;
  message: string;
  expiresAt: string;
}

export interface BannerView {
  id: string;
  title: string;
  imageUrl: string;
  linkType: string;
  linkValue: string | null;
  sort: number;
}

export interface FloorView {
  id: string;
  code: string;
  title: string;
  subtitle: string | null;
  floorType: string;
  config: Record<string, unknown>;
  sort: number;
}

export interface FlashSaleView {
  id: string;
  title: string;
  startsAt: string;
  endsAt: string;
  items: { spuId: string; skuId: string; spuTitle: string; salePriceMinor: number; stock: number }[];
}

export interface CouponAdminView {
  id: string;
  code: string;
  name: string;
  type: "FIXED" | "PERCENT";
  value: number;
  minSpendMinor: number;
  maxDiscountMinor: number | null;
  total: number;
  claimed: number;
  perUserLimit: number;
  startsAt: string;
  endsAt: string;
  status: string;
}

export function requestNonce(address: string, chainId: number): Promise<NonceResponse> {
  return request<NonceResponse>("/auth/nonce", { method: "POST", body: JSON.stringify({ address, chainId }) });
}

/** 管理员登录结果：开启 MFA 时只返回 mfaToken，验证动态码后才签发会话。 */
export interface AdminLoginResult {
  accessToken: string | null;
  refreshToken: string | null;
  expiresInSeconds: number;
  user: Session["user"];
  mustChangePassword?: boolean;
  mfaRequired?: boolean;
  mfaToken?: string;
}

/** 账号密码登录（匿名接口）；失败时 AdminApiError 携带后端错误码与 message。 */
export function loginWithPassword(username: string, password: string, deviceId: string): Promise<AdminLoginResult> {
  return request<AdminLoginResult>("/auth/login", {
    method: "POST",
    body: JSON.stringify({ username, password, deviceId }),
  });
}

export function verifyMfaLogin(mfaToken: string, code: string): Promise<Session> {
  return request<Session>("/auth/mfa/verify", {
    method: "POST",
    body: JSON.stringify({ mfaToken, code, deviceId: "admin-console" }),
  });
}

export function verifyLogin(address: string, chainId: number, signature: string, nonce: string): Promise<AdminLoginResult> {
  return request<AdminLoginResult>("/auth/verify", {
    method: "POST",
    body: JSON.stringify({ address, chainId, signature, nonce, deviceId: "admin-console" }),
  });
}

export interface MfaStatus {
  enabled: boolean;
}

export interface MfaSetup {
  secret: string;
  otpauthUrl: string;
  recoveryCodes: string[];
}

export function getMfaStatus(): Promise<MfaStatus> {
  return request<MfaStatus>("/auth/mfa/status");
}

export function setupMfa(): Promise<MfaSetup> {
  return request<MfaSetup>("/auth/mfa/setup", { method: "POST" });
}

export function confirmMfa(code: string): Promise<null> {
  return request<null>("/auth/mfa/confirm", { method: "POST", body: JSON.stringify({ code }) });
}

export function disableMfa(code: string): Promise<null> {
  return request<null>("/auth/mfa/disable", { method: "POST", body: JSON.stringify({ code }) });
}

export function listBanners(): Promise<BannerView[]> {
  return request<BannerView[]>("/marketing/banners");
}

export function createBanner(body: Record<string, unknown>): Promise<BannerView> {
  return request<BannerView>("/marketing/banners", { method: "POST", body: JSON.stringify(body) });
}

export function listFloors(): Promise<FloorView[]> {
  return request<FloorView[]>("/marketing/floors");
}

export function createFloor(body: Record<string, unknown>): Promise<FloorView> {
  return request<FloorView>("/marketing/floors", { method: "POST", body: JSON.stringify(body) });
}

export function listFlashSales(): Promise<FlashSaleView[]> {
  return request<FlashSaleView[]>("/marketing/flash-sales");
}

export function createFlashSale(body: Record<string, unknown>): Promise<FlashSaleView> {
  return request<FlashSaleView>("/marketing/flash-sales", { method: "POST", body: JSON.stringify(body) });
}

export function listCoupons(): Promise<CouponAdminView[]> {
  return request<CouponAdminView[]>("/marketing/coupons");
}

export function createCoupon(body: Record<string, unknown>): Promise<CouponAdminView> {
  return request<CouponAdminView>("/marketing/coupons", { method: "POST", body: JSON.stringify(body) });
}

export interface MerchantView {
  id: string;
  ownerUserId: string;
  name: string;
  slug: string;
  type: string;
  status: string;
  commissionBps: number;
  payoutAddress: string;
  contactName: string | null;
  contactPhone: string | null;
  reviewNote: string | null;
  createdAt: string;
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

export function listMerchants(status?: string): Promise<{ items: MerchantView[]; total: number }> {
  const query = new URLSearchParams({ page: "1", size: "50" });
  if (status) query.set("status", status);
  return request(`/merchants?${query.toString()}`);
}

export interface MerchantCommissionView {
  merchant: MerchantView;
  chainId: number;
  routerAddress: string;
  chainSyncEnabled: boolean;
}

export function getMerchantCommission(id: string): Promise<MerchantCommissionView> {
  return request<MerchantCommissionView>(`/merchants/${encodeURIComponent(id)}/commission`);
}

export function updateMerchantCommission(id: string, commissionBps: number): Promise<MerchantView> {
  return request<MerchantView>(`/merchants/${encodeURIComponent(id)}/commission`, {
    method: "PUT",
    body: JSON.stringify({ commissionBps }),
  });
}

export function decideMerchant(id: string, action: "approve" | "reject" | "suspend" | "resume", reason?: string): Promise<MerchantView> {
  return request<MerchantView>(`/merchants/${encodeURIComponent(id)}:${action}`, {
    method: "POST",
    body: action === "approve" || action === "resume" ? undefined : JSON.stringify({ reason: reason ?? "platform decision" }),
  });
}

export function listCategories(): Promise<CategoryNode[]> {
  return request<CategoryNode[]>("/categories");
}

export function createCategory(body: Record<string, unknown>): Promise<CategoryNode> {
  return request<CategoryNode>("/categories", { method: "POST", body: JSON.stringify(body) });
}

export function updateCategory(id: string, body: Record<string, unknown>): Promise<CategoryNode> {
  return request<CategoryNode>(`/categories/${encodeURIComponent(id)}`, { method: "PUT", body: JSON.stringify(body) });
}

export function deleteCategory(id: string): Promise<null> {
  return request<null>(`/categories/${encodeURIComponent(id)}`, { method: "DELETE" });
}

export interface ProductReviewQuery {
  keyword?: string;
  merchantId?: string;
  categoryId?: string;
  status?: string;
  page?: number;
  size?: number;
}

export function listReviewProducts(query: ProductReviewQuery = {}): Promise<{ items: ProductSummary[]; total: number }> {
  const params = new URLSearchParams({ page: String(query.page ?? 1), size: String(query.size ?? 50) });
  for (const key of ["keyword", "merchantId", "categoryId", "status"] as const) {
    const value = query[key];
    if (value) params.set(key, value);
  }
  return request(`/products?${params.toString()}`);
}

export interface PlatformProductInput {
  categoryId: string;
  title: string;
  subtitle?: string;
  description?: string;
  coverUrl?: string;
  /** 目录价格（最小单位 1e-6），由积分价按兑换比例换算。 */
  priceMinor: number;
  stock: number;
  skuTitle?: string;
}

export function createPlatformProduct(body: PlatformProductInput): Promise<ProductSummary> {
  return request<ProductSummary>("/products", { method: "POST", body: JSON.stringify(body) });
}

export interface PlatformProductSku {
  id: string;
  skuCode: string;
  title: string;
  priceMinor: number;
  status: string;
  available: number;
}

export interface PlatformProductDetail {
  id: string;
  categoryId: string;
  title: string;
  subtitle: string | null;
  description: string | null;
  coverUrl: string | null;
  status: string;
  skus: PlatformProductSku[];
}

export function getPlatformProduct(id: string): Promise<PlatformProductDetail> {
  return request<PlatformProductDetail>(`/products/${encodeURIComponent(id)}`);
}

export function updatePlatformProduct(id: string, body: PlatformProductInput): Promise<ProductSummary> {
  return request<ProductSummary>(`/products/${encodeURIComponent(id)}`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

export function reviewProduct(id: string, action: "approve" | "reject", reason?: string): Promise<unknown> {
  return request(`/products/${encodeURIComponent(id)}:${action}`, {
    method: "POST",
    body: action === "reject" ? JSON.stringify({ reason: reason ?? "platform review" }) : undefined,
  });
}

export interface AttributeTemplateView {
  id: string;
  categoryId: string | null;
  name: string;
  type: string;
  options: string[];
  required: boolean;
  sort: number;
  status: string;
}

export interface AttributeQuery {
  keyword?: string;
  categoryId?: string;
  status?: string;
  page?: number;
  size?: number;
}

export function listAttributes(query: AttributeQuery = {}): Promise<{ items: AttributeTemplateView[]; total: number }> {
  const params = new URLSearchParams({ page: String(query.page ?? 1), size: String(query.size ?? 20) });
  for (const key of ["keyword", "categoryId", "status"] as const) {
    const value = query[key];
    if (value) params.set(key, value);
  }
  return request(`/attributes?${params.toString()}`);
}

export function createAttribute(body: Record<string, unknown>): Promise<AttributeTemplateView> {
  return request<AttributeTemplateView>("/attributes", { method: "POST", body: JSON.stringify(body) });
}

export function updateAttribute(id: string, body: Record<string, unknown>): Promise<AttributeTemplateView> {
  return request<AttributeTemplateView>(`/attributes/${encodeURIComponent(id)}`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

/* ------------------------------------------------------------------ *
 * 订单与仲裁 / 财务对账
 * 类型由前端在本文件内定义（后端契约为冻结的外部契约，不修改 shared）。
 * ------------------------------------------------------------------ */

export interface PageData<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  hasNext?: boolean;
}

type QueryValue = string | number | boolean | null | undefined;

/** Builds a query string from typed filters; empty values are dropped. */
function toQuery(params: Record<string, QueryValue>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === null || value === "") continue;
    search.set(key, String(value));
  }
  const text = search.toString();
  return text ? `?${text}` : "";
}

export interface AdminOrderSummary {
  id: string;
  orderNo: string;
  buyerId: string;
  merchantId: string;
  status: string;
  currency: string;
  totalMinor: MinorValue;
  commissionMinor: MinorValue;
  paymentDeadline: string | null;
  paidAt: string | null;
  completedAt: string | null;
  createdAt: string;
}

export interface AdminOrderItem {
  id?: string;
  spuId?: string;
  skuId?: string;
  spuTitle?: string;
  skuTitle?: string | null;
  skuAttrs?: Record<string, unknown> | null;
  imageUrl?: string | null;
  unitPriceMinor?: MinorValue;
  qty?: number;
  amountMinor?: MinorValue;
}

export interface AdminOrderView {
  id: string;
  orderNo: string;
  buyerId: string;
  merchantId: string;
  status: string;
  currency: string;
  subtotalMinor?: MinorValue;
  shippingMinor?: MinorValue;
  discountMinor?: MinorValue;
  totalMinor: MinorValue;
  commissionMinor?: MinorValue;
  address?: Record<string, unknown> | null;
  buyerNote?: string | null;
  paymentDeadline?: string | null;
  paidAt?: string | null;
  completedAt?: string | null;
  createdAt?: string | null;
  items?: AdminOrderItem[];
}

export interface PaymentIntentView {
  id: string;
  orderNo: string;
  orderKey?: string | null;
  status: string;
  chainId?: number | null;
  tokenAddress?: string | null;
  tokenDecimals?: number | null;
  routerAddress?: string | null;
  merchantAddress?: string | null;
  amountMinor?: MinorValue;
  chainAmount?: string | null;
  feeBps?: number | null;
  feeAmountMinor?: MinorValue;
  expiresAt?: string | null;
  txHash?: string | null;
  blockNumber?: number | null;
  confirmations?: number | null;
  requiredConfirmations?: number | null;
  confirmedAt?: string | null;
  refundTxHash?: string | null;
  refundedAt?: string | null;
}

export interface ShipmentView {
  carrier: string | null;
  trackingNo: string | null;
  status: string | null;
  shippedAt: string | null;
  deliveredAt: string | null;
}

export interface OrderTimelineEntry {
  fromStatus: string | null;
  toStatus: string | null;
  actor: string | null;
  reason: string | null;
  createdAt: string;
}

export interface AdminOrderDetail {
  order: AdminOrderView;
  payment: PaymentIntentView | null;
  shipment: ShipmentView | null;
  timeline: OrderTimelineEntry[];
}

export interface OrderListQuery {
  status?: string;
  orderNo?: string;
  merchantId?: string;
  buyerId?: string;
  walletAddress?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listOrders(query: OrderListQuery = {}): Promise<PageData<AdminOrderSummary>> {
  return request<PageData<AdminOrderSummary>>(
    `/orders${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function getOrderDetail(orderNo: string): Promise<AdminOrderDetail> {
  return request<AdminOrderDetail>(`/orders/${encodeURIComponent(orderNo)}`);
}

export function getOrderHistory(orderNo: string): Promise<OrderTimelineEntry[]> {
  return request<OrderTimelineEntry[]>(`/orders/${encodeURIComponent(orderNo)}/history`);
}

export function getOrderPayment(orderNo: string): Promise<PaymentIntentView | null> {
  return request<PaymentIntentView | null>(`/orders/${encodeURIComponent(orderNo)}/payment`);
}

export interface AfterSaleAdminView {
  id: string;
  aftersaleNo: string;
  orderNo: string;
  orderId: string;
  merchantId: string | null;
  buyerId: string;
  orderStatus: string;
  orderTotalMinor: MinorValue;
  status: string;
  reason: string;
  createdAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
}

export interface AfterSaleListQuery {
  status?: string;
  page?: number;
  size?: number;
}

export function listAfterSales(query: AfterSaleListQuery = {}): Promise<PageData<AfterSaleAdminView>> {
  return request<PageData<AfterSaleAdminView>>(
    `/aftersales${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function decideAfterSale(
  aftersaleNo: string,
  action: "approve" | "reject",
  note: string,
): Promise<unknown> {
  return request<unknown>(`/aftersales/${encodeURIComponent(aftersaleNo)}:${action}`, {
    method: "POST",
    body: JSON.stringify({ note }),
  });
}

export interface ReconReportView {
  reportDate: string;
  chainId: number;
  totalIntents: number;
  confirmedIntents: number;
  mismatches: number;
  details: Record<string, unknown>[];
  createdAt: string;
}

export interface ReconReportQuery {
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export function listReconReports(query: ReconReportQuery = {}): Promise<PageData<ReconReportView>> {
  return request<PageData<ReconReportView>>(
    `/finance/recon/reports${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function runRecon(date?: string): Promise<ReconReportView> {
  return request<ReconReportView>(`/recon:run${toQuery({ date })}`, { method: "POST" });
}

export function exportReconReports(query: ReconReportQuery = {}): Promise<void> {
  return downloadCsv(`/finance/recon/reports/export${toQuery({ from: query.from, to: query.to })}`, "对账报告.csv");
}

export interface FinancePaymentQuery {
  status?: string;
  orderNo?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listFinancePayments(query: FinancePaymentQuery = {}): Promise<PageData<PaymentIntentView>> {
  return request<PageData<PaymentIntentView>>(
    `/finance/payments${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function exportFinancePayments(query: FinancePaymentQuery = {}): Promise<void> {
  return downloadCsv(`/finance/payments/export${toQuery({ ...query })}`, "支付流水.csv");
}

export interface LedgerEntryView {
  id: string;
  merchantId?: string | null;
  orderId?: string | null;
  entryType: string;
  amountMinor: MinorValue;
  status: string;
  availableAt?: string | null;
  createdAt: string;
  txHash?: string | null;
}

export interface LedgerQuery {
  merchantId?: string;
  orderId?: string;
  entryType?: string;
  status?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listLedgerEntries(query: LedgerQuery = {}): Promise<PageData<LedgerEntryView>> {
  return request<PageData<LedgerEntryView>>(
    `/finance/ledger${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function exportLedgerEntries(query: LedgerQuery = {}): Promise<void> {
  return downloadCsv(`/finance/ledger/export${toQuery({ ...query })}`, "结算账本.csv");
}

export interface PayoutView {
  id: string;
  payoutNo: string;
  merchantId: string;
  payoutAddress: string | null;
  amountMinor: MinorValue;
  status: string;
  chainId: number | null;
  txHash: string | null;
  submittedAt: string | null;
  confirmedAt: string | null;
  createdAt: string;
}

export interface PayoutQuery {
  merchantId?: string;
  status?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listPayouts(query: PayoutQuery = {}): Promise<PageData<PayoutView>> {
  return request<PageData<PayoutView>>(
    `/finance/payouts${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function exportPayouts(query: PayoutQuery = {}): Promise<void> {
  return downloadCsv(`/finance/payouts/export${toQuery({ ...query })}`, "提现记录.csv");
}

export function cancelPayout(payoutNo: string, reason: string): Promise<PayoutView> {
  return request<PayoutView>(`/finance/payouts/${encodeURIComponent(payoutNo)}:cancel`, {
    method: "POST",
    body: JSON.stringify({ reason }),
  });
}

// ---- points (v2.0) ----

export interface PointsProductView {
  id: string;
  title: string;
  subtitle: string | null;
  coverUrl: string;
  pointsPrice: number;
  stock: number;
  exchanged: number;
  perUserLimit: number;
  status: string;
  sort: number;
  createdAt: string;
}

export interface PointsAccountView {
  userId: string;
  userNo: number | null;
  /** 纯账号密码注册的用户没有钱包，为 null。 */
  wallet: string | null;
  nickname: string | null;
  balance: number;
  earnedTotal: number;
  spentTotal: number;
}

export interface PointsLedgerView {
  id: string;
  type: string;
  delta: number;
  balanceAfter: number;
  refType: string | null;
  refId: string | null;
  remark: string | null;
  createdAt: string;
}

export interface PointsRedemptionView {
  id: string;
  redemptionNo: string;
  productId: string;
  productTitle: string;
  pointsCost: number;
  quantity: number;
  status: string;
  createdAt: string;
}

export interface PointsRedemptionAdminView extends PointsRedemptionView {
  userId: string;
  userNo: number | null;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
}

export interface PointsRedemptionQuery {
  keyword?: string;
  teamOf?: string;
  productId?: string;
  status?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listPointsProducts(): Promise<PointsProductView[]> {
  return request<PointsProductView[]>("/points/products");
}

export function createPointsProduct(body: Record<string, unknown>): Promise<PointsProductView> {
  return request<PointsProductView>("/points/products", { method: "POST", body: JSON.stringify(body) });
}

export function updatePointsProduct(id: string, body: Record<string, unknown>): Promise<PointsProductView> {
  return request<PointsProductView>(`/points/products/${id}`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

export function deletePointsProduct(id: string): Promise<void> {
  return request<void>(`/points/products/${id}`, { method: "DELETE" });
}

export function changePointsProductStatus(id: string, status: string): Promise<PointsProductView> {
  return request<PointsProductView>(`/points/products/${id}:status`, {
    method: "POST",
    body: JSON.stringify({ status }),
  });
}

export function findPointsAccount(identifier: string): Promise<PointsAccountView> {
  return request<PointsAccountView>(`/points/users/${encodeURIComponent(identifier)}`);
}

export function grantPoints(body: { identifier: string; points: number; remark?: string }): Promise<PointsAccountView> {
  return request<PointsAccountView>("/points/grants", { method: "POST", body: JSON.stringify(body) });
}

export function listPointsLedger(userId: string): Promise<PointsLedgerView[]> {
  return request<PointsLedgerView[]>(`/points/ledger?userId=${encodeURIComponent(userId)}`);
}

export function listPointsRedemptions(
  query: PointsRedemptionQuery = {},
): Promise<PageData<PointsRedemptionAdminView>> {
  return request<PageData<PointsRedemptionAdminView>>(
    `/points/redemptions${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export interface PointsTeamMember {
  userId: string;
  userNo: number | null;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  roles: string[];
}

export interface PointsTeamMembers {
  owner: PointsTeamMember;
  teamSize: number;
  page: number;
  size: number;
  items: PointsTeamMember[];
}

export function listPointsTeamMembers(identifier: string, page = 1, size = 20): Promise<PointsTeamMembers> {
  const params = new URLSearchParams({ identifier, page: String(page), size: String(size) });
  return request<PointsTeamMembers>(`/points/team-members?${params.toString()}`);
}

export interface PointsTeamSummary {
  ownerId: string;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  teamSize: number;
}

export function getPointsTeamSummary(identifier: string): Promise<PointsTeamSummary> {
  return request<PointsTeamSummary>(`/points/team-summary?identifier=${encodeURIComponent(identifier)}`);
}

export function exportPointsRedemptions(query: PointsRedemptionQuery = {}): Promise<void> {
  return downloadCsv(`/points/redemptions/export${toQuery({ ...query })}`, "积分兑换记录.csv");
}

export interface PointsGrantAdminView {
  id: string;
  userId: string;
  userNo: number | null;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  points: number;
  balanceAfter: number;
  remark: string | null;
  createdAt: string;
}

export interface PointsYieldAdminView {
  id: string;
  redemptionNo: string | null;
  userId: string;
  userNo: number | null;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  productTitle: string | null;
  points: number;
  remark: string | null;
  createdAt: string;
}

export interface PointsYieldQuery {
  keyword?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listPointsYields(query: PointsYieldQuery = {}): Promise<PageData<PointsYieldAdminView>> {
  const params = new URLSearchParams({ page: String(query.page ?? 1), size: String(query.size ?? 20) });
  if (query.keyword) params.set("keyword", query.keyword);
  if (query.createdFrom) params.set("createdFrom", query.createdFrom);
  if (query.createdTo) params.set("createdTo", query.createdTo);
  return request<PageData<PointsYieldAdminView>>(`/points/yields?${params.toString()}`);
}

export function exportPointsYields(query: PointsYieldQuery = {}): Promise<void> {
  const params = new URLSearchParams();
  if (query.keyword) params.set("keyword", query.keyword);
  if (query.createdFrom) params.set("createdFrom", query.createdFrom);
  if (query.createdTo) params.set("createdTo", query.createdTo);
  return downloadCsv(`/points/yields/export?${params.toString()}`, "积分产出记录.csv");
}

export interface PointsGrantQuery {
  keyword?: string;
  createdFrom?: string;
  createdTo?: string;
  page?: number;
  size?: number;
}

export function listPointsGrants(query: PointsGrantQuery = {}): Promise<PageData<PointsGrantAdminView>> {
  return request<PageData<PointsGrantAdminView>>(
    `/points/grants${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function exportPointsGrants(query: PointsGrantQuery = {}): Promise<void> {
  return downloadCsv(`/points/grants/export${toQuery({ ...query })}`, "积分发放记录.csv");
}

// ---- 系统设置 / 后台账号（v2.0） ----

export interface AdminAccountView {
  userId: string;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  roles: string[];
  status: string;
  mustChangePassword: boolean;
  createdAt: string;
}

export function listAdminAccounts(): Promise<AdminAccountView[]> {
  return request<AdminAccountView[]>("/system/admins");
}

export function createAdminAccount(body: {
  username: string;
  password: string;
  role: string;
}): Promise<AdminAccountView> {
  return request<AdminAccountView>("/system/admins", { method: "POST", body: JSON.stringify(body) });
}

export function resetAdminPassword(userId: string, password: string): Promise<void> {
  return request<void>(`/system/admins/${userId}:reset-password`, {
    method: "POST",
    body: JSON.stringify({ password }),
  });
}

export function forceAdminPasswordChange(userId: string): Promise<void> {
  return request<void>(`/system/admins/${userId}:force-password-change`, { method: "POST" });
}

export function changeLoginPassword(oldPassword: string, newPassword: string): Promise<void> {
  return request<void>("/auth/password", {
    method: "PUT",
    body: JSON.stringify({ oldPassword, newPassword }),
  });
}

// ---- 系统设置 / 前端账号（v2.0） ----

export interface FrontUserView {
  userId: string;
  userNo: number | null;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  roles: string[];
  status: string;
  inviteCode: string;
  mustChangePassword: boolean;
  createdAt: string;
}

export interface FrontUserQuery {
  keyword?: string;
  status?: string;
  page?: number;
  size?: number;
}

export function listFrontUsers(query: FrontUserQuery = {}): Promise<PageData<FrontUserView>> {
  return request<PageData<FrontUserView>>(
    `/system/users${toQuery({ ...query, page: query.page ?? 1, size: query.size ?? 20 })}`,
  );
}

export function updateFrontUserStatus(userId: string, status: string): Promise<FrontUserView> {
  return request<FrontUserView>(`/system/users/${userId}:status`, {
    method: "POST",
    body: JSON.stringify({ status }),
  });
}

export function resetFrontUserPassword(userId: string, password: string): Promise<void> {
  return request<void>(`/system/users/${userId}:reset-password`, {
    method: "POST",
    body: JSON.stringify({ password }),
  });
}

export function forceFrontUserPasswordChange(userId: string): Promise<void> {
  return request<void>(`/system/users/${userId}:force-password-change`, { method: "POST" });
}

// ---- 图片上传（复用 MinIO / S3）----

export interface StoredMediaFile {
  key: string;
  url: string;
}

export async function uploadPointsCover(file: File): Promise<StoredMediaFile> {
  const formData = new FormData();
  formData.append("file", file);
  const response = await fetchWithAuth("/points/media", { method: "POST", body: formData });
  const body = (await response.json()) as ApiEnvelope<StoredMediaFile>;
  if (!response.ok || body.code !== "OK" || !body.data) {
    throw new AdminApiError(body.code, body.message ?? "上传失败", response.status);
  }
  return body.data;
}

export async function uploadProductCover(file: File): Promise<StoredMediaFile> {
  const formData = new FormData();
  formData.append("file", file);
  const response = await fetchWithAuth("/products/media", { method: "POST", body: formData });
  const body = (await response.json()) as ApiEnvelope<StoredMediaFile>;
  if (!response.ok || body.code !== "OK" || !body.data) {
    throw new AdminApiError(body.code, body.message ?? "上传失败", response.status);
  }
  return body.data;
}

// ---- 积分产出设置（v2.0） ----

export interface PointsYieldSettingsView {
  monthlyRateBps: number;
  pointsPerUsdt: number;
  updatedAt: string | null;
}

export function getPointsYieldSettings(): Promise<PointsYieldSettingsView> {
  return request<PointsYieldSettingsView>("/points/yield-settings");
}

export function updatePointsYieldSettings(monthlyRateBps: number): Promise<PointsYieldSettingsView> {
  return request<PointsYieldSettingsView>("/points/yield-settings", {
    method: "PUT",
    body: JSON.stringify({ monthlyRateBps }),
  });
}
