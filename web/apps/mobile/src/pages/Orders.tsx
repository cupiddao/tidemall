import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { listOrders, ORDER_STATUS_LABELS } from "../lib/orders";
import { fetchMyCatalogRedemptions, usePointsRate } from "../lib/points";

export default function Orders() {
  const rate = usePointsRate();
  const pointsPerUsdt = rate.data?.pointsPerUsdt ?? 100;
  const query = useQuery({ queryKey: ["orders"], queryFn: listOrders });
  const catalog = useQuery({ queryKey: ["points", "catalog-redemptions"], queryFn: fetchMyCatalogRedemptions });
  const catalogItems = catalog.data ?? [];
  const hasAny = (query.data?.items.length ?? 0) + catalogItems.length > 0;

  return (
    <div className="pb-24">
      <header className="sticky top-0 z-10 flex h-12 items-center justify-center border-b border-[var(--line)] bg-white/95 text-sm font-semibold backdrop-blur-xl">
        我的订单
      </header>
      {query.isLoading ? <p className="p-6 text-sm text-[var(--text-2)]">加载中…</p> : null}
      {query.isError ? <p className="p-6 text-sm text-[var(--text-2)]">订单加载失败，请稍后重试</p> : null}
      {query.data && !hasAny ? (
        <div className="p-10 text-center text-sm text-[var(--text-2)]">
          还没有订单或积分兑换记录
          <Link to="/" className="ml-1 text-brand">去逛逛</Link>
        </div>
      ) : null}
      <div className="mt-3 space-y-3 px-3">
        {(query.data?.items ?? []).map((order) => {
          const points = Math.max(1, Math.ceil((order.totalMinor * pointsPerUsdt) / 1_000_000));
          return (
            <Link key={order.id} to={`/orders/${encodeURIComponent(order.orderNo)}`}
              className="block rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
              <div className="flex items-center justify-between text-xs text-[var(--text-3)]">
                <span className="font-num">{order.orderNo}</span>
                <span>{ORDER_STATUS_LABELS[order.status] ?? order.status}</span>
              </div>
              <div className="mt-2 flex items-center justify-between">
                <span className="text-sm">{order.itemCount} 件商品</span>
                <span className="font-num text-sm font-semibold text-price">
                  {points.toLocaleString("zh-CN")} 积分
                </span>
              </div>
              <p className="mt-1 text-[11px] text-[var(--text-3)]">
                {new Date(order.createdAt).toLocaleString("zh-CN")}
              </p>
            </Link>
          );
        })}
      </div>

      {catalogItems.length ? (
        <section className="mt-4 px-3">
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-sm font-semibold">积分兑换记录</h2>
            <Link to="/points/orders" className="text-[11px] text-brand">积分订单 ›</Link>
          </div>
          <div className="space-y-3">
            {catalogItems.map((item) => (
              <Link key={item.id} to="/points/orders"
                className="block rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
                <div className="flex items-center justify-between text-xs text-[var(--text-3)]">
                  <span className="line-clamp-1">{item.spuTitle ?? "积分商品"}</span>
                  <span>已兑换</span>
                </div>
                <div className="mt-2 flex items-center justify-between">
                  <span className="text-sm">{item.quantity} 件 · {item.skuTitle ?? "默认规格"}</span>
                  <span className="font-num text-sm font-semibold text-price">
                    {item.pointsCost.toLocaleString("zh-CN")} 积分
                  </span>
                </div>
                <p className="mt-1 text-[11px] text-[var(--text-3)]">订单号 {item.redemptionNo}</p>
                <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
                  {new Date(item.createdAt).toLocaleString("zh-CN")}
                </p>
              </Link>
            ))}
          </div>
        </section>
      ) : null}
    </div>
  );
}
