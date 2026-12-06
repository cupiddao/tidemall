import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { confirmOrder, getOrder, ORDER_STATUS_LABELS } from "../lib/orders";
import { usePointsRate } from "../lib/points";

export default function OrderDetail() {
  const { orderNo } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const rate = usePointsRate();
  const pointsPerUsdt = rate.data?.pointsPerUsdt ?? 100;
  const [error, setError] = useState<string | null>(null);
  const query = useQuery({
    queryKey: ["order", orderNo],
    queryFn: () => getOrder(orderNo!),
    enabled: Boolean(orderNo),
  });
  const confirm = useMutation({
    mutationFn: () => confirmOrder(orderNo!),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["order", orderNo] });
      void queryClient.invalidateQueries({ queryKey: ["orders"] });
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : "确认收货失败"),
  });
  const order = query.data;
  const points = order ? Math.max(1, Math.ceil((order.totalMinor * pointsPerUsdt) / 1_000_000)) : 0;
  const canConfirm = order?.status === "SHIPPED";

  return (
    <div className="pb-24">
      <header className="sticky top-0 z-10 flex h-12 items-center justify-center border-b border-[var(--line)] bg-white/95 text-sm font-semibold backdrop-blur-xl">
        <button type="button" aria-label="返回" onClick={() => navigate(-1)}
          className="absolute left-3 text-lg text-[var(--text-2)]">‹</button>
        订单详情
      </header>
      {query.isLoading ? <p className="p-6 text-sm text-[var(--text-2)]">加载中…</p> : null}
      {query.isError ? <p className="p-6 text-sm text-[var(--text-2)]">订单加载失败</p> : null}
      {order ? (
        <div className="space-y-3 px-3 pt-3">
          <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
            <div className="flex items-center justify-between">
              <span className="text-sm font-semibold">{ORDER_STATUS_LABELS[order.status] ?? order.status}</span>
              <span className="text-[11px] text-[var(--text-3)]">{order.orderNo}</span>
            </div>
            <p className="mt-2 text-[11px] text-[var(--text-3)]">下单时间 {new Date(order.createdAt).toLocaleString("zh-CN")}</p>
          </section>
          <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
            {order.items.map((item) => (
              <div key={`${item.skuTitle}-${item.qty}`} className="flex gap-3 py-2">
                {item.imageUrl ? <img src={item.imageUrl} alt={item.spuTitle} className="h-14 w-14 rounded-lg object-cover" /> : null}
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium">{item.spuTitle}</p>
                  <p className="text-[11px] text-[var(--text-3)]">{item.skuTitle} × {item.qty}</p>
                </div>
              </div>
            ))}
            <div className="mt-2 flex items-center justify-between border-t border-black/5 pt-3 text-sm">
              <span>合计消耗</span>
              <span className="font-num font-semibold text-price">{points.toLocaleString("zh-CN")} 积分</span>
            </div>
          </section>
          <section className="rounded-2xl bg-white p-4 text-sm shadow-[var(--shadow-card)]">
            <h2 className="mb-1 font-semibold">收货信息</h2>
            <p className="text-[var(--text-2)]">
              {String(order.address.receiverName ?? "")} {String(order.address.phone ?? "")}
            </p>
            <p className="text-[var(--text-2)]">{String(order.address.detail ?? "")}</p>
            {order.buyerNote ? <p className="mt-1 text-[11px] text-[var(--text-3)]">备注：{order.buyerNote}</p> : null}
          </section>
          {error ? <p className="text-center text-[11px] text-red-500">{error}</p> : null}
          {canConfirm ? (
            <button type="button" onClick={() => confirm.mutate()} disabled={confirm.isPending}
              className="w-full rounded-full bg-brand-gradient py-2.5 text-sm font-semibold text-white disabled:opacity-50">
              {confirm.isPending ? "处理中…" : "确认收货"}
            </button>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
