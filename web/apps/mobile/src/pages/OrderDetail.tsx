import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, useParams } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import { useSessionToken } from "../lib/session";
import {
  applyAfterSale,
  confirmReceipt,
  getAfterSale,
  getOrder,
  getShipment,
} from "../lib/shop";

const STATUS_LABELS: Record<string, { label: string; tone: string }> = {
  AWAITING_PAYMENT: { label: "待付款", tone: "text-price" },
  PAID: { label: "待发货", tone: "text-brand" },
  FULFILLING: { label: "备货中", tone: "text-brand" },
  SHIPPED: { label: "待收货", tone: "text-brand" },
  COMPLETED: { label: "已完成", tone: "text-[var(--text-3)]" },
  AFTER_SALE: { label: "售后中", tone: "text-price" },
  REFUNDING: { label: "退款中", tone: "text-price" },
  REFUNDED: { label: "已退款", tone: "text-[var(--text-3)]" },
  CLOSED: { label: "已关闭", tone: "text-[var(--text-3)]" },
};

const AFTERSALE_LABELS: Record<string, string> = {
  REQUESTED: "等待商家处理",
  APPROVED: "已同意，等待链上退款",
  REJECTED: "已拒绝",
  CLOSED: "已关闭",
};

export default function OrderDetail() {
  const { orderNo = "" } = useParams<{ orderNo: string }>();
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);

  const orderQuery = useQuery({
    queryKey: ["order", orderNo],
    queryFn: () => getOrder(orderNo),
    enabled: Boolean(token && orderNo),
  });
  const shipmentQuery = useQuery({
    queryKey: ["shipment", orderNo],
    queryFn: () => getShipment(orderNo),
    enabled: Boolean(token && orderNo && orderQuery.data && orderQuery.data.status !== "PAID"),
    retry: false,
  });
  const afterSaleQuery = useQuery({
    queryKey: ["aftersale", orderNo],
    queryFn: () => getAfterSale(orderNo),
    enabled: Boolean(token && orderNo && orderQuery.data),
    retry: false,
  });

  const confirmMutation = useMutation({
    mutationFn: () => confirmReceipt(orderNo),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["order", orderNo] });
      void queryClient.invalidateQueries({ queryKey: ["orders"] });
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : "确认收货失败"),
  });
  const afterSaleMutation = useMutation({
    mutationFn: () => applyAfterSale(orderNo, reason.trim()),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["order", orderNo] });
      void queryClient.invalidateQueries({ queryKey: ["aftersale", orderNo] });
      void queryClient.invalidateQueries({ queryKey: ["orders"] });
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : "申请售后失败"),
  });

  if (!token) {
    return <p className="px-4 pt-10 text-center text-sm text-[var(--text-2)]">登录后查看订单</p>;
  }

  const order = orderQuery.data;
  if (orderQuery.isLoading) {
    return <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>;
  }
  if (!order) {
    return (
      <div className="px-4 pt-10 text-center">
        <p className="text-sm text-[var(--text-3)]">订单不存在或加载失败</p>
        <Link to="/orders" className="mt-3 inline-block text-sm text-brand">
          返回订单列表
        </Link>
      </div>
    );
  }

  const status = STATUS_LABELS[order.status] ?? { label: order.status, tone: "text-[var(--text-3)]" };
  const aftersale = afterSaleQuery.data;

  return (
    <div className="px-3 pb-28 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <Link to="/orders" className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">订单详情</h1>
        <span className="w-10" />
      </div>

      <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <header className="flex items-center justify-between text-xs">
          <span className="text-[var(--text-3)]">{order.orderNo}</span>
          <span className={status.tone}>{status.label}</span>
        </header>
        <p className="mt-3 text-2xl font-bold text-price">{formatUsdt(order.totalMinor)}</p>
        <p className="mt-1 text-[11px] text-[var(--text-3)]">
          下单时间 {new Date(order.createdAt).toLocaleString()}
        </p>
      </section>

      {shipmentQuery.data ? (
        <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
          <p className="text-xs text-[var(--text-3)]">物流信息</p>
          <div className="mt-2 flex items-center justify-between">
            <p className="text-sm font-medium">{shipmentQuery.data.carrier}</p>
            <span className="text-xs text-[var(--text-3)]">{shipmentQuery.data.status}</span>
          </div>
          <p className="mt-1 text-sm text-[var(--text-2)]">{shipmentQuery.data.trackingNo}</p>
          <p className="mt-1 text-[11px] text-[var(--text-3)]">
            发货时间 {new Date(shipmentQuery.data.shippedAt).toLocaleString()}
          </p>
        </section>
      ) : null}

      <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <p className="text-xs text-[var(--text-3)]">收货信息</p>
        <p className="mt-2 text-sm">{String(order.address.receiverName ?? "")}</p>
        <p className="mt-1 text-xs text-[var(--text-2)]">
          {String(order.address.phone ?? "")} · {String(order.address.detail ?? "")}
        </p>
      </section>

      <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <p className="text-xs text-[var(--text-3)]">商品</p>
        <div className="mt-2 space-y-3">
          {order.items.map((item) => (
            <div key={item.id} className="flex items-center justify-between">
              <div>
                <p className="text-sm">{item.spuTitle}</p>
                <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
                  {item.skuTitle} × {item.qty}
                </p>
              </div>
              <p className="text-sm font-medium">{formatUsdt(item.amountMinor)}</p>
            </div>
          ))}
        </div>
      </section>

      {aftersale ? (
        <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
          <p className="text-xs text-[var(--text-3)]">售后</p>
          <p className="mt-2 text-sm">{AFTERSALE_LABELS[aftersale.status] ?? aftersale.status}</p>
          <p className="mt-1 text-[11px] text-[var(--text-3)]">{aftersale.reason}</p>
          {aftersale.decisionNote ? (
            <p className="mt-1 text-[11px] text-[var(--text-3)]">商家备注：{aftersale.decisionNote}</p>
          ) : null}
        </section>
      ) : null}

      <div className="mt-4 space-y-2">
        {order.status === "AWAITING_PAYMENT" ? (
          <Link
            to={`/pay/${order.orderNo}`}
            className="block rounded-full bg-brand py-2.5 text-center text-sm font-medium text-white"
          >
            去支付
          </Link>
        ) : null}
        {order.status === "SHIPPED" ? (
          <button
            type="button"
            disabled={confirmMutation.isPending}
            onClick={() => confirmMutation.mutate()}
            className="w-full rounded-full bg-brand py-2.5 text-sm font-medium text-white disabled:opacity-60"
          >
            {confirmMutation.isPending ? "确认中…" : "确认收货"}
          </button>
        ) : null}
        {order.status === "COMPLETED" && !aftersale ? (
          <div className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
            <p className="text-xs text-[var(--text-3)]">申请售后</p>
            <textarea
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              rows={3}
              maxLength={500}
              placeholder="请描述售后原因"
              className="mt-2 w-full rounded-xl border border-black/10 p-3 text-sm outline-none focus:border-brand"
            />
            <button
              type="button"
              disabled={afterSaleMutation.isPending || reason.trim().length === 0}
              onClick={() => afterSaleMutation.mutate()}
              className="mt-2 w-full rounded-full border border-brand py-2 text-sm text-brand disabled:opacity-50"
            >
              {afterSaleMutation.isPending ? "提交中…" : "提交售后申请"}
            </button>
          </div>
        ) : null}
        {error ? <p className="text-center text-[11px] text-red-500">{error}</p> : null}
      </div>
    </div>
  );
}
