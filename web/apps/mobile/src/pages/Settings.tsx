import { useState } from "react";
import { Link } from "react-router-dom";
import { APP_ROUTES } from "../components/appRoutes";
import { useSignOut } from "../components/useSignOut";
import { getSessionExpiresAt, useSessionToken } from "../lib/session";

function formatExpiry(expiresAt: number | null): string {
  if (expiresAt === null) return "未记录";
  const date = new Date(expiresAt);
  if (Number.isNaN(date.getTime())) return "未记录";
  return date.toLocaleString();
}

export default function Settings() {
  const token = useSessionToken();
  const { signOut, pending } = useSignOut();
  const [notice, setNotice] = useState<string | null>(null);

  const loggedIn = Boolean(token);
  const expiresAt = getSessionExpiresAt();
  const expired = loggedIn && expiresAt !== null && expiresAt <= Date.now();

  async function handleSignOut() {
    setNotice(null);
    const result = await signOut();
    if (loggedIn && result.remoteRevoked) {
      setNotice("已退出登录，服务器会话已注销");
    } else if (loggedIn) {
      setNotice("已退出登录，本地凭证已清除（服务器注销请求未完成）");
    } else {
      setNotice("已退出登录");
    }
  }

  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <Link to={APP_ROUTES.me} className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">设置</h1>
        <span className="w-10" />
      </header>

      <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold">会话状态</h2>
          <span
            className={`inline-flex items-center gap-1 text-[11px] ${
              loggedIn ? "text-[var(--success)]" : "text-[var(--text-3)]"
            }`}
          >
            <span
              className={`h-1.5 w-1.5 rounded-full ${
                loggedIn ? "bg-[var(--success)]" : "bg-[var(--text-3)]"
              }`}
            />
            {loggedIn ? "已登录" : "未登录"}
          </span>
        </div>

        <dl className="mt-3 space-y-2 text-xs">
          <div className="flex items-center justify-between gap-3">
            <dt className="text-[var(--text-3)]">登录方式</dt>
            <dd className="text-[var(--text-2)]">账号密码</dd>
          </div>
          <div className="flex items-center justify-between gap-3">
            <dt className="text-[var(--text-3)]">访问令牌</dt>
            <dd className="text-[var(--text-2)]">{loggedIn ? "已保存在本机" : "无"}</dd>
          </div>
          <div className="flex items-center justify-between gap-3">
            <dt className="text-[var(--text-3)]">过期时间</dt>
            <dd className="text-right text-[var(--text-2)]">{loggedIn ? formatExpiry(expiresAt) : "—"}</dd>
          </div>
        </dl>

        {expired ? (
          <p className="mt-2 text-[11px] text-price">本地会话可能已过期，请重新登录</p>
        ) : null}

        <p className="mt-3 text-[11px] leading-5 text-[var(--text-3)]">
          退出登录会请求服务器注销刷新令牌，并清除本机保存的访问令牌；无论请求成功与否，本机凭证都会被清除。
        </p>

        <button
          type="button"
          onClick={() => void handleSignOut()}
          disabled={pending || !loggedIn}
          className="mt-4 w-full rounded-full bg-brand py-3 text-sm font-medium text-white shadow-sm disabled:opacity-50"
        >
          {pending ? "退出中…" : "退出登录"}
        </button>

        {notice ? (
          <p role="status" className="mt-2 text-center text-[11px] leading-5 text-[var(--text-2)]">
            {notice}
          </p>
        ) : null}
      </section>

      <Link
        to={APP_ROUTES.paymentPassword}
        className="mt-3 flex items-center justify-between rounded-2xl bg-white px-4 py-3.5 text-sm shadow-[var(--shadow-card)] active:bg-black/[0.02]"
      >
        <span>支付密码</span>
        <span className="text-[var(--text-3)]">›</span>
      </Link>

      <p className="mt-3 px-1 text-[11px] leading-5 text-[var(--text-3)]">
        需要帮助？
        <Link to={APP_ROUTES.help} className="ml-1 text-brand underline">
          查看帮助与客服
        </Link>
      </p>
    </div>
  );
}
