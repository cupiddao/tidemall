import { Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { APP_ROUTES } from "../components/appRoutes";
import {
  fetchMyCatalogRedemptions,
  fetchMyPointsRedemptions,
  fetchMyPointsYields,
  type CatalogRedemptionView,
  type PointsRedemptionView,
  type PointsYieldPositionView,
} from "../lib/points";
import { useSessionToken } from "../lib/session";

const STATUS_META: Record<string, { label: string; tone: string; dot: string }> = {
  COMPLETED: { label: "兑换成功", tone: "text-[var(--success)]", dot: "bg-[var(--success)]" },
  CANCELLED: { label: "已取消", tone: "text-[var(--text-3)]", dot: "bg-[var(--text-4)]" },
};

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

function RedemptionCard({ redemption }: { redemption: PointsRedemptionView }) {
  const status = STATUS_META[redemption.status] ?? {
    label: redemption.status,
    tone: "text-[var(--text-3)]",
    dot: "bg-[var(--text-4)]",
  };
  return (
    <article className="fintech-card p-4">
      <header className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="line-clamp-2 text-sm font-semibold text-[var(--text-1)]">
            {redemption.productTitle}
          </p>
          <p className="mt-1 text-[11px] text-[var(--text-3)]">
            订单号 {redemption.redemptionNo}
          </p>
          <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
            {new Date(redemption.createdAt).toLocaleString("zh-CN")}
          </p>
        </div>
        <span className={`flex shrink-0 items-center gap-1 text-[11px] font-medium ${status.tone}`}>
          <span className={`h-1.5 w-1.5 rounded-full ${status.dot}`} />
          {status.label}
        </span>
      </header>
      <div className="mt-3 flex items-end justify-between border-t border-dashed border-[var(--line)] pt-3">
        <span className="text-[11px] text-[var(--text-3)]">
          兑换 {redemption.quantity} 份 · 积分订单
        </span>
        <span className="font-num text-lg font-bold text-price">
          -{formatPoints(redemption.pointsCost)}
          <span className="ml-1 text-[11px] font-medium text-[var(--text-3)]">积分</span>
        </span>
      </div>
    </article>
  );
}

function YieldPositionCard({ position, monthlyRate }: { position: PointsYieldPositionView; monthlyRate: number }) {
  const finished = position.status === "FINISHED";
  const progress = Math.min(100, Math.round((position.periodsPaid / position.totalPeriods) * 100));
  return (
    <article className="fintech-card p-4">
      <header className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="line-clamp-1 text-sm font-semibold text-[var(--text-1)]">
            {position.productTitle}
          </p>
          <p className="mt-1 text-[11px] text-[var(--text-3)]">
            本金 {formatPoints(position.principal)} 积分 · 月化 {monthlyRate.toFixed(2)}%
          </p>
        </div>
        <span
          className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] ${
            finished
              ? "bg-black/[0.05] text-[var(--text-3)]"
              : "bg-[var(--brand-soft)] text-brand"
          }`}
        >
          {finished ? "已结束" : "产出中"}
        </span>
      </header>
      <div className="mt-3 grid grid-cols-2 gap-2 text-[11px]">
        <div>
          <p className="text-[var(--text-3)]">累计产出</p>
          <p className="font-num mt-0.5 text-sm font-semibold text-[var(--success)]">
            +{formatPoints(position.totalYield)}
          </p>
        </div>
        <div className="text-right">
          <p className="text-[var(--text-3)]">每期约</p>
          <p className="font-num mt-0.5 text-sm font-semibold">
            +{formatPoints(position.estimatedPeriodYield)}
          </p>
        </div>
      </div>
      <div className="mt-2 h-1 overflow-hidden rounded-full bg-[var(--line)]">
        <span className="block h-full rounded-full bg-brand-gradient-wide" style={{ width: `${progress}%` }} />
      </div>
      <div className="mt-1.5 flex items-center justify-between text-[10px] text-[var(--text-3)]">
        <span>
          第 {position.periodsPaid}/{position.totalPeriods} 期
        </span>
        <span>
          {finished
            ? "已满 180 天"
            : `下次产出 ${new Date(position.nextPayoutAt).toLocaleDateString("zh-CN")}`}
        </span>
      </div>
    </article>
  );
}

export default function PointsOrders() {
  const token = useSessionToken();
  const query = useQuery({
    queryKey: ["points", "redemptions"],
    queryFn: fetchMyPointsRedemptions,
    enabled: Boolean(token),
  });

  const yieldsQuery = useQuery({
    queryKey: ["points", "yields"],
    queryFn: fetchMyPointsYields,
    enabled: Boolean(token),
  });
  const catalogQuery = useQuery({
    queryKey: ["points", "catalog-redemptions"],
    queryFn: fetchMyCatalogRedemptions,
    enabled: Boolean(token),
  });
  const catalogRedemptions = catalogQuery.data ?? [];
  const items = query.data ?? [];
  const totalPoints = items.reduce((sum, item) => sum + item.pointsCost, 0);
  const yields = yieldsQuery.data;
  const monthlyRate = (yields?.monthlyRateBps ?? 0) / 100;

  return (
    <div className="min-h-screen px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <Link to={APP_ROUTES.me} aria-label="返回" className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-lg leading-none text-[var(--text-2)] shadow-[var(--shadow-card)]">
          ‹
        </Link>
        <h1 className="text-base font-semibold">积分订单</h1>
        <Link to={APP_ROUTES.points} className="text-xs text-brand">
          去兑换 ›
        </Link>
      </header>

      {!token ? (
        <div className="fintech-card p-5 text-center">
          <p className="text-sm text-[var(--text-2)]">登录后查看积分订单</p>
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.pointsOrders }}
            className="mt-3 inline-block rounded-full bg-brand-gradient px-4 py-2 text-xs font-semibold text-white"
          >
            去登录
          </Link>
        </div>
      ) : (
        <>
          <section className="fintech-hero rounded-2xl px-4 py-4 text-white shadow-[var(--shadow-soft)]">
            <p className="text-[11px] text-white/70">累计兑换</p>
            <div className="mt-1 flex items-baseline gap-2">
              <span className="font-num text-2xl font-bold">{items.length}</span>
              <span className="text-[11px] text-white/70">笔</span>
              <span className="ml-auto text-[11px] text-white/70">消耗积分</span>
              <span className="font-num text-lg font-semibold text-[#f2dfa8]">
                {formatPoints(totalPoints)}
              </span>
            </div>
          </section>

          {yieldsQuery.data ? (
            <section className="mt-3">
              <div className="mb-2 flex items-end justify-between px-1">
                <div>
                  <h2 className="text-sm font-semibold">积分产出</h2>
                  <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
                    兑换后每 10 天产出一次，最多 180 天（18 期）
                  </p>
                </div>
                <span className="rounded-full bg-[var(--gold-soft)] px-2 py-0.5 text-[10px] font-semibold text-[#8a6410]">
                  月化 {monthlyRate.toFixed(2)}%
                </span>
              </div>
              {yields!.positions.length ? (
                <div className="space-y-2">
                  {yields!.positions.map((position) => (
                    <YieldPositionCard key={position.id} position={position} monthlyRate={monthlyRate} />
                  ))}
                </div>
              ) : (
                <p className="fintech-card p-4 text-[11px] text-[var(--text-3)]">
                  兑换积分商品后自动开始产出，每 10 天到账一次。
                </p>
              )}
              {yields!.records.length ? (
                <div className="fintech-card mt-2 p-3">
                  <p className="mb-1.5 text-[11px] font-medium text-[var(--text-2)]">产出明细</p>
                  <ul className="space-y-1.5">
                    {yields!.records.slice(0, 5).map((record) => (
                      <li key={record.id} className="flex items-center justify-between text-[11px]">
                        <span className="line-clamp-1 text-[var(--text-3)]">{record.remark}</span>
                        <span className="font-num shrink-0 font-semibold text-[var(--success)]">
                          +{formatPoints(record.points)}
                        </span>
                      </li>
                    ))}
                  </ul>
                </div>
              ) : null}
            </section>
          ) : null}

          {catalogRedemptions.length ? (
            <section className="mt-3">
              <h2 className="mb-2 px-1 text-sm font-semibold">商城商品兑换</h2>
              <div className="space-y-2">
                {catalogRedemptions.map((item: CatalogRedemptionView) => (
                  <article key={item.id} className="fintech-card p-4">
                    <header className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="line-clamp-2 text-sm font-semibold">{item.spuTitle}</p>
                        <p className="mt-1 text-[11px] text-[var(--text-3)]">
                          订单号 {item.redemptionNo}
                        </p>
                        <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
                          {item.skuTitle} · {new Date(item.createdAt).toLocaleString("zh-CN")}
                        </p>
                      </div>
                      <span className="shrink-0 rounded-full bg-[var(--brand-soft)] px-2 py-0.5 text-[10px] text-brand">
                        积分兑换
                      </span>
                    </header>
                    <div className="mt-3 flex items-end justify-between border-t border-dashed border-[var(--line)] pt-3">
                      <span className="text-[11px] text-[var(--text-3)]">兑换 {item.quantity} 件</span>
                      <span className="font-num text-lg font-bold text-price">
                        -{formatPoints(item.pointsCost)}
                        <span className="ml-1 text-[11px] font-medium text-[var(--text-3)]">积分</span>
                      </span>
                    </div>
                  </article>
                ))}
              </div>
            </section>
          ) : null}

          {query.isLoading ? (
            <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>
          ) : query.isError ? (
            <p className="py-10 text-center text-sm text-[var(--text-3)]">
              积分订单加载失败，请稍后重试
            </p>
          ) : !items.length ? (
            <div className="py-16 text-center">
              <p className="text-sm text-[var(--text-3)]">还没有积分订单</p>
              <Link
                to={APP_ROUTES.points}
                className="mt-3 inline-block rounded-full bg-brand-gradient px-5 py-2 text-sm font-medium text-white"
              >
                去积分兑换
              </Link>
            </div>
          ) : (
            <div className="mt-3 space-y-2">
              {items.map((redemption) => (
                <RedemptionCard key={redemption.id} redemption={redemption} />
              ))}
            </div>
          )}
        </>
      )}
    </div>
  );
}
