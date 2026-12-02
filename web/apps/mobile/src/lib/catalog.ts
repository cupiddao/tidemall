import { api } from "./api";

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

export interface ProductDetail {
  id: string;
  merchantId: string;
  merchantName: string;
  categoryId: string;
  title: string;
  subtitle: string | null;
  description: string | null;
  coverUrl: string | null;
  attrs: Record<string, unknown>;
  skus: SkuView[];
  createdAt: string;
}

export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  hasNext: boolean;
}

export interface UiProduct {
  id: string;
  title: string;
  priceMinor: number;
  originalPriceMinor?: number | null;
  coverUrl?: string | null;
  coverEmoji?: string;
  merchant?: string;
  tag?: string;
}

export async function fetchCategories(): Promise<CategoryNode[]> {
  return api.get<CategoryNode[]>("/categories");
}

export async function fetchProducts(
  params: { keyword?: string; categoryId?: string; page?: number; size?: number } = {},
): Promise<PageResult<ProductSummary>> {
  const search = new URLSearchParams();
  if (params.keyword) search.set("keyword", params.keyword);
  if (params.categoryId) search.set("categoryId", params.categoryId);
  search.set("page", String(params.page ?? 1));
  search.set("size", String(params.size ?? 20));
  return api.get<PageResult<ProductSummary>>(`/products?${search.toString()}`);
}

export async function fetchProduct(spuId: string): Promise<ProductDetail> {
  return api.get<ProductDetail>(`/products/${encodeURIComponent(spuId)}`);
}

export function toUiProduct(item: ProductSummary): UiProduct {
  return {
    id: item.id,
    title: item.title,
    priceMinor: item.minPriceMinor,
    coverUrl: item.coverUrl,
    tag: item.subtitle ?? undefined,
  };
}

export interface BannerView {
  id: string;
  title: string;
  imageUrl: string;
  linkType: string;
  linkValue: string | null;
  sort: number;
}

export interface HomeFloor {
  id: string;
  code: string;
  title: string;
  subtitle: string | null;
  floorType: string;
  config: Record<string, unknown>;
  sort: number;
  products: ProductSummary[];
}

export interface FlashSaleItemView {
  spuId: string;
  skuId: string;
  spuTitle: string;
  coverUrl: string | null;
  salePriceMinor: number;
  originalPriceMinor: number | null;
  stock: number;
  sold: number;
  sort: number;
}

export interface FlashSaleView {
  id: string;
  title: string;
  startsAt: string;
  endsAt: string;
  items: FlashSaleItemView[];
}

export interface CouponView {
  id: string;
  code: string;
  name: string;
  type: "FIXED" | "PERCENT";
  value: number;
  minSpendMinor: number;
  maxDiscountMinor: number | null;
  startsAt: string;
  endsAt: string;
  remaining: number;
  claimedByMe: boolean;
}

export interface HomeResponse {
  banners: BannerView[];
  floors: HomeFloor[];
  flashSales: FlashSaleView[];
  coupons: CouponView[];
  recommended: ProductSummary[];
}

export interface CouponApplication {
  couponId: string;
  code: string;
  discountMinor: number;
}

export interface CouponClaimView {
  id: string;
  couponId: string;
  code: string;
  name: string;
  type: "FIXED" | "PERCENT";
  value: number;
  minSpendMinor: number;
  maxDiscountMinor: number | null;
  status: string;
  claimedAt: string;
  usedAt: string | null;
}

export async function fetchHome(): Promise<HomeResponse> {
  return api.get<HomeResponse>("/home");
}

export async function fetchCoupons(): Promise<CouponView[]> {
  return api.get<CouponView[]>("/coupons");
}

export async function fetchMyCoupons(status = "UNUSED"): Promise<CouponClaimView[]> {
  return api.get<CouponClaimView[]>(`/coupons/mine?status=${encodeURIComponent(status)}`);
}

export async function claimCoupon(couponId: string): Promise<CouponView> {
  return api.post<CouponView>(`/coupons/${encodeURIComponent(couponId)}:claim`);
}

export async function applyCoupon(
  code: string,
  subtotalMinor: number,
  merchantId: string,
): Promise<CouponApplication> {
  return api.post<CouponApplication>("/coupons/apply", { code, subtotalMinor, merchantId });
}
