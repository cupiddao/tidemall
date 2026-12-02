import { useState } from "react";
import { Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { APP_ROUTES } from "../components/appRoutes";
import { fetchTeamRedemptions } from "../lib/points";
import { useSessionToken } from "../lib/session";

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

function memberLabel(item: {
  nickname: string | null;
  wallet: string | null;
  loginName: string | null;
  userId: string;
}): string {
  return item.nickname ?? item.wallet ?? (item.loginName ? `账号 ${item.loginName}` : `用户 ${item.userId.slice(0, 8)}`);
}

function memberDetail(item: { wallet: string | null; loginName: string | null }): string {
  if (item.wallet) return `钱包 ${item.wallet.slice(0, 6)}…${item.wallet.slice(-4)}`;
  if (item.loginName) return `账号 ${item.loginName}`;
  return "团队成员";
}

export default function PointsTeam() {
  const token = useSessionToken();
  const [page, setPage] = useState(1);
  const size = 10;

  const teamQuery = useQuery({
    queryKey: ["points", "team", page, size],
    queryFn: () => fetchTeamRedemptions(page, size),
    enabled: Boolean(token),
  });

  const total = teamQuery.data?.total ?? 0;
  const totalPages = Math.max(1, Math.ceil(total / size));

  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-4 flex items-center justify-between">
        <Link
          to={APP_ROUTES.points}
          aria-label="返回积分兑换"
          className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-lg leading-none text-[var(--text-2)] shadow-[var(--shadow-card)]"
        >
          ‹
        </Link>
        <h1 className="text-base font-semibold">团队明细</h1>
        <span className="w-8" />
      </header>

      {!token ? (
        <div className="rounded-2xl bg-white p-5 text-center shadow-[var(--shadow-card)]">
          <p className="text-sm text-[var(--text-2)]">登录后可查看团队成员的积分兑换记录</p>
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.pointsTeam }}
            className="mt-3 inline-block rounded-full bg-brand-gradient px-4 py-2 text-xs font-semibold text-white"
          >
            去登录
          </Link>
        </div>
      ) : teamQuery.isLoading ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>
      ) : teamQuery.isError ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">
          团队明细加载失败
          <button type="button" className="ml-1 underline" onClick={() => void teamQuery.refetch()}>
            重试
          </button>
        </p>
      ) : (
        <>
          <section
            className="rounded-2xl px-5 py-4 text-white shadow-[var(--shadow-card)]"
            style={{ background: "var(--brand-gradient)" }}
          >
            <p className="text-xs opacity-80">我的团队（含多级下级）</p>
            <p className="font-num mt-1 text-2xl font-bold">
              {teamQuery.data?.teamSize ?? 0} <span className="text-sm font-normal">人</span>
            </p>
            <p className="mt-1 text-[11px] opacity-80">
              共 {formatPoints(total)} 条兑换记录
            </p>
          </section>

          <section className="mt-4">
            <h2 className="mb-2 text-sm font-semibold">团队成员兑换</h2>
            {!teamQuery.data?.items.length ? (
              <p className="rounded-xl bg-orange-50 p-3 text-[11px] text-[var(--text-2)]">
                团队暂无兑换记录。邀请好友后，他们的兑换会显示在这里。
              </p>
            ) : (
              <div className="space-y-2">
                {teamQuery.data.items.map((item) => (
                  <article
                    key={item.id}
                    className="rounded-2xl bg-white p-3 shadow-[var(--shadow-card)]"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium">{memberLabel(item)}</p>
                        <p className="mt-0.5 text-[10px] text-[var(--text-3)]">{memberDetail(item)}</p>
                      </div>
                      <p className="font-num shrink-0 text-sm font-semibold text-price">
                        -{formatPoints(item.pointsCost)}
                      </p>
                    </div>
                    <div className="mt-2 flex items-center justify-between text-[11px] text-[var(--text-2)]">
                      <span className="truncate">
                        {item.productTitle}
                        {item.quantity > 1 ? ` ×${item.quantity}` : ""}
                      </span>
                      <span className="shrink-0 text-[10px] text-[var(--text-3)]">
                        {new Date(item.createdAt).toLocaleString("zh-CN")}
                      </span>
                    </div>
                  </article>
                ))}
              </div>
            )}

            {total > size ? (
              <div className="mt-4 flex items-center justify-center gap-3">
                <button
                  type="button"
                  disabled={page <= 1}
                  onClick={() => setPage((current) => Math.max(1, current - 1))}
                  className="rounded-full border border-black/10 bg-white px-4 py-1.5 text-xs text-[var(--text-2)] disabled:opacity-40"
                >
                  上一页
                </button>
                <span className="text-[11px] text-[var(--text-3)]">
                  {page}/{totalPages}
                </span>
                <button
                  type="button"
                  disabled={page >= totalPages}
                  onClick={() => setPage((current) => Math.min(totalPages, current + 1))}
                  className="rounded-full border border-black/10 bg-white px-4 py-1.5 text-xs text-[var(--text-2)] disabled:opacity-40"
                >
                  下一页
                </button>
              </div>
            ) : null}
          </section>
        </>
      )}
    </div>
  );
}
