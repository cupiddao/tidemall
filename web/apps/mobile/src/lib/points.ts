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
  /** 当前登录用户（匿名时为 0）在该商品上已兑换的份数。 */
  redeemedByMe: number;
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
  quantity: number,
  paymentPassword: string,
): Promise<PointsRedemptionView> {
  return api.post<PointsRedemptionView>(`/points/products/${productId}:redeem`, {
    quantity,
    paymentPassword,
  });
}

export function fetchMyPointsRedemptions(): Promise<PointsRedemptionView[]> {
  return api.get<PointsRedemptionView[]>("/points/redemptions");
}

export interface TeamRedemptionView {
  id: string;
  userId: string;
  wallet: string | null;
  loginName: string | null;
  nickname: string | null;
  productTitle: string;
  pointsCost: number;
  quantity: number;
  status: string;
  createdAt: string;
}

export interface TeamRedemptionsView {
  teamSize: number;
  items: TeamRedemptionView[];
  page: number;
  size: number;
  total: number;
}

export function fetchTeamRedemptions(page: number, size: number): Promise<TeamRedemptionsView> {
  return api.get<TeamRedemptionsView>(`/points/team/redemptions?page=${page}&size=${size}`);
}

export interface PointsYieldPositionView {
  id: string;
  redemptionId: string;
  productTitle: string;
  principal: number;
  totalYield: number;
  estimatedPeriodYield: number;
  periodsPaid: number;
  totalPeriods: number;
  status: string;
  startsAt: string;
  nextPayoutAt: string;
  endsAt: string;
}

export interface PointsYieldRecordView {
  id: string;
  points: number;
  remark: string;
  createdAt: string;
}

export interface PointsYieldOverviewView {
  monthlyRateBps: number;
  totalPeriods: number;
  totalPrincipal: number;
  totalYield: number;
  activeCount: number;
  positions: PointsYieldPositionView[];
  records: PointsYieldRecordView[];
}

export function fetchMyPointsYields(): Promise<PointsYieldOverviewView> {
  return api.get<PointsYieldOverviewView>("/points/yields");
}
