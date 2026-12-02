import { api } from "./api";

export interface PointsAccountView {
  userId: string;
  balance: number;
  earnedTotal: number;
  spentTotal: number;
}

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

export interface PointsRedemptionView {
  id: string;
  productId: string;
  productTitle: string;
  pointsCost: number;
  quantity: number;
  status: string;
  createdAt: string;
}

export function fetchPointsAccount(): Promise<PointsAccountView> {
  return api.get<PointsAccountView>("/points/account");
}

export function fetchPointsProducts(): Promise<PointsProductView[]> {
  return api.get<PointsProductView[]>("/points/products");
}

/** POST /points/products/{productId}:redeem — 兑换 1 份，消费前校验支付密码。 */
export function redeemPointsProduct(
  productId: string,
  paymentPassword: string,
): Promise<PointsRedemptionView> {
  return api.post<PointsRedemptionView>(`/points/products/${productId}:redeem`, {
    paymentPassword,
  });
}

export function fetchMyPointsRedemptions(): Promise<PointsRedemptionView[]> {
  return api.get<PointsRedemptionView[]>("/points/redemptions");
}
