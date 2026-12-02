import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { changeLoginPassword } from "../lib/api";
import { APP_ROUTES } from "../components/appRoutes";
import { clearPasswordChangeFlag, isPasswordChangeRequired, useSessionToken } from "../lib/session";

const inputClass =
  "mt-1 w-full rounded-xl border border-black/10 bg-[var(--bg-page)] px-3 py-2.5 text-sm text-[var(--text-1)] outline-none placeholder:text-[var(--text-3)] focus:border-brand/60";

export default function ChangePassword() {
  const token = useSessionToken();
  const navigate = useNavigate();
  const forced = isPasswordChangeRequired();
  const [oldPassword, setOldPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit() {
    if (pending) return;
    if (!oldPassword) {
      setError("请输入当前密码");
      return;
    }
    if (newPassword.length < 8 || newPassword.length > 64) {
      setError("新密码长度需在 8-64 位之间");
      return;
    }
    if (newPassword !== confirmPassword) {
      setError("两次输入的新密码不一致");
      return;
    }
    setPending(true);
    setError(null);
    try {
      await changeLoginPassword(oldPassword, newPassword);
      clearPasswordChangeFlag();
      navigate(APP_ROUTES.me, { replace: true });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "修改失败");
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="min-h-screen px-3 pb-10 pt-4">
      <header className="mb-4 flex items-center justify-between">
        <Link
          to={token ? APP_ROUTES.me : APP_ROUTES.login}
          aria-label="返回"
          className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-lg leading-none text-[var(--text-2)] shadow-[var(--shadow-card)]"
        >
          ‹
        </Link>
        <h1 className="text-base font-semibold">修改登录密码</h1>
        <span className="w-8" />
      </header>

      {!token ? (
        <div className="rounded-2xl bg-white p-5 text-center shadow-[var(--shadow-card)]">
          <p className="text-sm text-[var(--text-2)]">登录后才能修改登录密码</p>
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.changePassword }}
            className="mt-3 inline-block rounded-full bg-brand-gradient px-4 py-2 text-xs font-semibold text-white"
          >
            去登录
          </Link>
        </div>
      ) : (
        <form
          onSubmit={(event) => {
            event.preventDefault();
            void submit();
          }}
          className="rounded-2xl bg-white p-5 shadow-[var(--shadow-card)]"
          noValidate
        >
          {forced ? (
            <p className="mb-3 rounded-xl bg-orange-50 px-3 py-2 text-[11px] leading-5 text-orange-600">
              管理员要求你先修改登录密码。
            </p>
          ) : null}
          <label className="block text-xs text-[var(--text-2)]">
            当前密码
            <input
              type="password"
              value={oldPassword}
              onChange={(event) => setOldPassword(event.target.value)}
              autoComplete="current-password"
              placeholder="当前登录密码"
              className={inputClass}
            />
          </label>
          <label className="mt-4 block text-xs text-[var(--text-2)]">
            新密码
            <input
              type="password"
              value={newPassword}
              onChange={(event) => setNewPassword(event.target.value)}
              autoComplete="new-password"
              placeholder="8-64 位新密码"
              className={inputClass}
            />
          </label>
          <label className="mt-4 block text-xs text-[var(--text-2)]">
            确认新密码
            <input
              type="password"
              value={confirmPassword}
              onChange={(event) => setConfirmPassword(event.target.value)}
              autoComplete="new-password"
              placeholder="再次输入新密码"
              className={inputClass}
            />
          </label>
          {error ? (
            <p role="alert" className="mt-3 rounded-xl bg-red-50 px-3 py-2 text-[11px] text-red-500">
              {error}
            </p>
          ) : null}
          <button
            type="submit"
            disabled={pending}
            className="mt-5 w-full rounded-full bg-brand-gradient py-3 text-sm font-semibold text-white disabled:opacity-50"
          >
            {pending ? "保存中…" : "保存新密码"}
          </button>
        </form>
      )}
    </div>
  );
}
