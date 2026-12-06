import { api } from "./api";

export interface OrderItemView {
  spuTitle: string;
  skuTitle: string;
  imageUrl: string | null;
  unitPriceMinor: number;
  qty: number;
  amountMinor: number;
}

export interface OrderView {
  id: string;
  orderNo: string;
  status: string;
  subtotalMinor: number;
  shippingMinor: number;
  discountMinor: number;
  totalMinor: number;
  address: Record<string, unknown>;
  buyerNote: string | null;
  paidAt: string | null;
  createdAt: string;
  items: OrderItemView[];
}

export interface OrderSummary {
  id: string;
  orderNo: string;
  status: string;
  totalMinor: number;
  itemCount: number;
  createdAt: string;
}

export interface CreatePointsOrderInput {
  skuId: string;
  quantity: number;
  receiverName: string;
  phone: string;
  detail: string;
  buyerNote?: string;
  paymentPassword: string;
}

export const ORDER_STATUS_LABELS: Record<string, string> = {
  AWAITING_PAYMENT: "待支付",
  PAID: "待发货",
  FULFILLING: "备货中",
  SHIPPED: "待收货",
  COMPLETED: "已完成",
  AFTER_SALE: "售后中",
  REFUNDING: "退款中",
  REFUNDED: "已退款",
  CLOSED: "已关闭",
};

export function createPointsOrder(input: CreatePointsOrderInput): Promise<OrderView> {
  return api.post<OrderView>(
    "/orders/points",
    {
      items: [{ skuId: input.skuId, qty: input.quantity }],
      address: {
        receiverName: input.receiverName.trim(),
        phone: input.phone.trim(),
        detail: input.detail.trim(),
      },
      buyerNote: input.buyerNote?.trim() || null,
      paymentPassword: input.paymentPassword,
    },
    crypto.randomUUID(),
  );
}

export function listOrders(): Promise<{ items: OrderSummary[]; total: number; page: number; size: number }> {
  return api.get("/orders?page=1&size=50");
}

export function getOrder(orderNo: string): Promise<OrderView> {
  return api.get(`/orders/${encodeURIComponent(orderNo)}`);
}

export function confirmOrder(orderNo: string): Promise<OrderView> {
  return api.post(`/orders/${encodeURIComponent(orderNo)}:confirm`);
}
