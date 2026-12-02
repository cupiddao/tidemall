import { useState } from "react";
import { Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { APP_ROUTES } from "../components/appRoutes";
import { fetchReferral } from "../lib/referral";
import { useSessionToken } from "../lib/session";

type CopyTarget = "code" | "link";

function formatInvitedAt(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString("zh-CN", {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export default function Invite() {
  const token = useSessionToken();
  const [copied, setCopied] = useState<CopyTarget | null>(null);
  const [copyFailed, setCopyFailed] = useState<CopyTarget | null>(null);

  const referralQuery = useQuery({
    queryKey: ["referral"],
    queryFn: fetchReferral,
    enabled: Boolean(token),
  });

  const inviteCode = referralQuery.data?.inviteCode ?? "";
  // 邀请链接固定指向登录页的邀请码参数，登录/注册页会预填并转大写。
  const inviteLink = inviteCode
    ? `${window.location.origin}${APP_ROUTES.login}?invite=${encodeURIComponent(inviteCode)}`
    : "";

  async function copy(target: CopyTarget, value: string) {
    setCopied(null);
    setCopyFailed(null);
    try {
      // 非 HTTPS / 旧浏览器可能没有 clipboard，此时降级为手动复制提示。
      if (!navigator.clipboard?.writeText) throw new Error("clipboard unavailable");
      await navigator.clipboard.writeText(value);
      setCopied(target);
    } catch {
      setCopyFailed(target);
    }
  }

  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <Link to={APP_ROUTES.me} className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">邀请好友</h1>
        <span className="w-10" />
      </header>

      {!token ? (
        <section className="rounded-2xl bg-white p-5 shadow-[var(--shadow-card)]">
          <p className="text-sm font-semibold">登录后查看你的邀请码</p>
          <p className="mt-2 text-[11px] leading-5 text-[var(--text-2)]">
            每位用户都有唯一邀请码。好友注册或首次钱包登录时填写邀请码，即可绑定上下级关系。
          </p>
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.invite }}
            className="mt-4 inline-block rounded-full bg-brand-gradient px-5 py-2 text-xs font-semibold text-white shadow-sm"
          >
            登录 / 注册
          </Link>
        </section>
      ) : referralQuery.isLoading ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>
      ) : referralQuery.isError ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">
          邀请信息加载失败
          <button type="button" className="ml-1 underline" onClick={() => void referralQuery.refetch()}>
            重试
          </button>
        </p>
      ) : referralQuery.data ? (
        <>
          <section
            className="relative overflow-hidden rounded-2xl px-5 py-6 text-white shadow-[var(--shadow-card)]"
            style={{ background: "var(--brand-gradient)" }}
          >
            <p className="text-[11px] opacity-80">我的邀请码</p>
            <p className="font-num mt-2 select-all text-3xl font-bold tracking-[0.18em]">
              {referralQuery.data.inviteCode}
            </p>
            <button
              type="button"
              onClick={() => void copy("code", referralQuery.data!.inviteCode)}
              className="mt-4 rounded-full bg-white px-4 py-1.5 text-xs font-medium text-brand shadow-sm active:opacity-80"
            >
              {copied === "code" ? "已复制" : "复制邀请码"}
            </button>
            {copyFailed === "code" ? (
              <p className="mt-2 text-[11px] leading-5 opacity-90">
                复制失败，请手动选择上方邀请码复制。
              </p>
            ) : null}
            <span className="pointer-events-none absolute -right-6 -top-6 h-24 w-24 rounded-full bg-white/15" />
            <span className="pointer-events-none absolute -bottom-8 right-10 h-16 w-16 rounded-full bg-white/10" />
          </section>

          <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
            <p className="text-xs font-semibold">邀请链接</p>
            <p className="mt-2 select-all break-all rounded-xl bg-[var(--bg-muted,#f7f7f9)] px-3 py-2 text-[11px] leading-5 text-[var(--text-2)]">
              {inviteLink}
            </p>
            <button
              type="button"
              onClick={() => void copy("link", inviteLink)}
              className="mt-3 rounded-full bg-brand px-4 py-1.5 text-xs font-medium text-white shadow-sm active:opacity-80"
            >
              {copied === "link" ? "已复制" : "复制链接"}
            </button>
            {copyFailed === "link" ? (
              <p className="mt-2 text-[11px] leading-5 text-[var(--text-3)]">
                复制失败，请手动选择上方链接复制。
              </p>
            ) : null}
            <p className="mt-3 text-[10px] leading-4 text-[var(--text-3)]">
              好友打开链接后会自动预填邀请码，注册或首次钱包登录时完成绑定。
            </p>
          </section>

          <section className="mt-4">
            <div className="mb-2 flex items-center justify-between">
              <h2 className="text-sm font-semibold">我邀请的好友</h2>
              <span className="text-[11px] text-[var(--text-3)]">
                已邀请 {referralQuery.data.invitedCount} 人
              </span>
            </div>
            {!referralQuery.data.invitees.length ? (
              <p className="rounded-2xl bg-white py-8 text-center text-xs text-[var(--text-2)] shadow-[var(--shadow-card)]">
                还没有邀请好友，分享邀请码即可绑定上下级
              </p>
            ) : (
              <div className="divide-y divide-black/5 rounded-2xl bg-white px-4 shadow-[var(--shadow-card)]">
                {referralQuery.data.invitees.map((invitee, index) => (
                  <div
                    key={`${invitee.displayName}-${invitee.invitedAt}-${index}`}
                    className="flex items-center justify-between py-3"
                  >
                    <p className="truncate text-sm">{invitee.displayName}</p>
                    <p className="shrink-0 text-[10px] text-[var(--text-3)]">
                      {formatInvitedAt(invitee.invitedAt)}
                    </p>
                  </div>
                ))}
              </div>
            )}
            <p className="mt-3 px-1 text-[10px] leading-5 text-[var(--text-3)]">
              绑定关系在好友注册时确定，暂不支持修改。
            </p>
          </section>
        </>
      ) : null}
    </div>
  );
}
