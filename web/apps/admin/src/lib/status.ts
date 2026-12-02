export const ORDER_STATUS_LABELS: Record<string, string> = {
  AWAITING_PAYMENT: "待支付",
  PAID: "已支付",
  FULFILLING: "备货中",
  SHIPPED: "已发货",
  COMPLETED: "已完成",
  AFTER_SALE: "售后中",
  REFUNDING: "退款中",
  REFUNDED: "已退款",
  CLOSED: "已关闭",
};

export const AFTERSALE_STATUS_LABELS: Record<string, string> = {
  REQUESTED: "待处理",
  APPROVED: "已同意",
  REJECTED: "已拒绝",
  CLOSED: "已关闭",
};

export const PAYMENT_STATUS_LABELS: Record<string, string> = {
  INITIATED: "待支付",
  TX_SEEN: "已见交易",
  CONFIRMING: "确认中",
  CONFIRMED: "已确认",
  EXPIRED: "已过期",
  REORGED: "链重组",
  UNDERPAID: "支付不足",
  LATE_PAYMENT: "迟到支付",
  REFUND_PENDING: "待退款",
  REFUNDED: "已退款",
};

export const LEDGER_ENTRY_LABELS: Record<string, string> = {
  SALE: "销售",
  COMMISSION: "佣金",
  REFUND: "退款",
  ADJUSTMENT: "调整",
  PAYOUT: "提现",
};

export const LEDGER_STATUS_LABELS: Record<string, string> = {
  PENDING: "待入账",
  AVAILABLE: "可用",
  PAID: "已结算",
  REVERSED: "已冲正",
};

export const PAYOUT_STATUS_LABELS: Record<string, string> = {
  REQUESTED: "待审批",
  SUBMITTED: "已提交链上",
  CONFIRMED: "已确认",
  CANCELLED: "已取消",
};

export const SHIPMENT_STATUS_LABELS: Record<string, string> = {
  CREATED: "已创建",
  SHIPPED: "已发货",
  IN_TRANSIT: "运输中",
  DELIVERED: "已签收",
};

export const STATUS_COLORS: Record<string, string> = {
  AWAITING_PAYMENT: "gold",
  PAID: "blue",
  FULFILLING: "geekblue",
  SHIPPED: "cyan",
  COMPLETED: "green",
  AFTER_SALE: "orange",
  REFUNDING: "volcano",
  REFUNDED: "purple",
  CLOSED: "default",
  REQUESTED: "orange",
  APPROVED: "green",
  REJECTED: "red",
  INITIATED: "default",
  TX_SEEN: "blue",
  CONFIRMING: "processing",
  CONFIRMED: "green",
  EXPIRED: "default",
  REORGED: "red",
  UNDERPAID: "volcano",
  LATE_PAYMENT: "gold",
  REFUND_PENDING: "orange",
  PENDING: "gold",
  AVAILABLE: "green",
  SUBMITTED: "blue",
  CANCELLED: "default",
  REVERSED: "purple",
  CREATED: "default",
  IN_TRANSIT: "processing",
  DELIVERED: "green",
};

/** Fallback lookup when a table does not pass an explicit label map. */
export const ALL_STATUS_LABELS: Record<string, string> = {
  ...ORDER_STATUS_LABELS,
  ...PAYMENT_STATUS_LABELS,
  ...AFTERSALE_STATUS_LABELS,
  ...LEDGER_STATUS_LABELS,
  ...PAYOUT_STATUS_LABELS,
  ...SHIPMENT_STATUS_LABELS,
};

export function statusOptions(
  labels: Record<string, string>,
  allLabel = "全部状态",
): { value: string; label: string }[] {
  return [
    { value: "", label: allLabel },
    ...Object.entries(labels).map(([value, label]) => ({ value, label })),
  ];
}
