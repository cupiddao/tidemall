import { api } from "./api";

export interface PaymentIntentView {
  id: string;
  orderNo: string;
  orderKey: `0x${string}`;
  status: string;
  chainId: number;
  tokenAddress: `0x${string}`;
  tokenDecimals: number;
  routerAddress: `0x${string}`;
  merchantAddress: `0x${string}`;
  amountMinor: number;
  chainAmount: string;
  feeBps: number;
  feeAmountMinor: number;
  expiresAt: string;
  txHash: string | null;
  blockNumber: number | null;
  confirmations: number;
  requiredConfirmations: number;
  confirmedAt: string | null;
}

export function createPaymentIntent(orderNo: string): Promise<PaymentIntentView> {
  return api.post<PaymentIntentView>(`/orders/${encodeURIComponent(orderNo)}/payment-intent`);
}

export function getPaymentIntent(orderNo: string): Promise<PaymentIntentView> {
  return api.get<PaymentIntentView>(`/orders/${encodeURIComponent(orderNo)}/payment`);
}
