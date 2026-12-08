import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { APP_ROUTES } from "../components/appRoutes";
import { PROFILE_MENU, isProfileEntryEnabled } from "../components/profileMenu";
import { fetchReferral } from "../lib/referral";
import { useSessionNickname, useSessionToken, useSessionUserNo } from "../lib/session";

export default function Profile() {
  const token = useSessionToken();
  const nickname = useSessionNickname();
  const userNo = useSessionUserNo();
  const loggedIn = Boolean(token);
  const accountLabel = nickname || (loggedIn ? "已登录账号" : "未登录");
  const accountKind = "账号";
  const [copied, setCopied] = useState<"code" | "link" | null>(null);
  const referral = useQuery({
    queryKey: ["referral"],
    queryFn: fetchReferral,
    enabled: loggedIn,
  });
  const inviteCode = referral.data?.inviteCode ?? "";
  const inviteLink = inviteCode
    ? `${window.location.origin}/login?invite=${encodeURIComponent(inviteCode)}`
    : "";

  async function copy(value: string, kind: "code" | "link") {
    try {
      await navigator.clipboard.writeText(value);
    } catch {
      const textarea = document.createElement("textarea");
      textarea.value = value;
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand("copy");
      textarea.remove();
    }
    setCopied(kind);
    window.setTimeout(() => setCopied(null), 1800);
  }

  return (
    <div className="px-3 pt-6">
      <div className="fintech-hero rounded-2xl px-5 py-6 text-white shadow-[var(--shadow-soft)]">
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0">
            <p className="text-xs opacity-80">{loggedIn ? accountKind : "未登录"}</p>
            <p className="mt-1 truncate text-lg font-semibold">{accountLabel}</p>
            {loggedIn && userNo ? (
              <p className="mt-1 text-[11px] opacity-75">用户ID {userNo}</p>
            ) : null}
          </div>
          <div className="flex shrink-0 flex-col items-end gap-2">
            {!loggedIn ? (
              <Link
                to={APP_ROUTES.login}
                state={{ from: APP_ROUTES.me }}
                className="rounded-full bg-white px-4 py-2 text-sm font-medium text-brand shadow-sm active:opacity-80"
              >
                登录 / 注册
              </Link>
            ) : null}
          </div>
        </div>
        <p className="mt-4 text-[11px] opacity-80">
          {loggedIn
            ? "已通过账号密码登录，积分与兑换记录实时同步"
            : "使用账号密码登录，安全便捷"}
        </p>
      </div>

      {loggedIn ? (
        <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-xs text-[var(--text-3)]">我的邀请码</p>
              <p className="font-num mt-1 text-xl font-extrabold tracking-[0.18em] text-brand">
                {referral.isLoading ? "加载中…" : inviteCode || "-"}
              </p>
            </div>
            <span className="rounded-full bg-[var(--brand-soft)] px-2 py-1 text-[10px] text-brand">
              邀请好友
            </span>
          </div>
          <div className="mt-3 grid grid-cols-2 gap-2">
            <button
              type="button"
              disabled={!inviteCode}
              onClick={() => void copy(inviteCode, "code")}
              className="rounded-full border border-brand/20 py-2 text-xs font-semibold text-brand disabled:opacity-40"
            >
              {copied === "code" ? "已复制邀请码" : "复制邀请码"}
            </button>
            <button
              type="button"
              disabled={!inviteLink}
              onClick={() => void copy(inviteLink, "link")}
              className="rounded-full bg-brand-gradient py-2 text-xs font-semibold text-white disabled:opacity-40"
            >
              {copied === "link" ? "已复制邀请链接" : "复制邀请链接"}
            </button>
          </div>
          <p className="mt-2 text-[10px] text-[var(--text-3)]">
            好友打开链接注册时会自动填写邀请码。
          </p>
        </section>
      ) : null}

      <div className="mt-3 divide-y divide-black/5 rounded-2xl bg-white">
        {PROFILE_MENU.map((entry) =>
          isProfileEntryEnabled(entry) ? (
            <Link
              key={entry.label}
              to={entry.to}
              className="flex items-center justify-between px-4 py-3.5 text-sm active:bg-black/[0.02]"
            >
              <span>{entry.label}</span>
              <span className="text-[var(--text-3)]">›</span>
            </Link>
          ) : (
            <div
              key={entry.label}
              aria-disabled="true"
              className="flex items-center justify-between px-4 py-3.5 text-sm text-[var(--text-2)]"
            >
              <span className="flex flex-col">
                <span>{entry.label}</span>
                {entry.hint ? (
                  <span className="mt-0.5 text-[10px] text-[var(--text-3)]">{entry.hint}</span>
                ) : null}
              </span>
              <span className="rounded-full bg-black/5 px-2 py-0.5 text-[10px] text-[var(--text-3)]">
                {entry.unavailableReason}
              </span>
            </div>
          ),
        )}
      </div>
    </div>
  );
}
