import { useState } from "react";
import type { FormEvent } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { ApiError } from "@tidemall/shared";
import { APP_ROUTES } from "../components/appRoutes";
import { WalletButton } from "../components/WalletButton";
import { loginWithPassword, registerAccount, saveSession } from "../lib/api";
import { isValidInviteCodeFormat, normalizeInviteCode } from "../lib/referral";
import { useSessionToken } from "../lib/session";

type Tab = "wallet" | "login" | "register";

const USERNAME_HINT = "4-64 位，字母或数字开头，可含字母、数字、. _ @ -";

const INVITE_CODE_HINT = "邀请码为 4-16 位字母或数字，不填则视为无邀请人。";

const inputClass =
  "mt-1 w-full rounded-xl border border-black/10 bg-[var(--bg-page)] px-3 py-2.5 text-sm text-[var(--text-1)] outline-none placeholder:text-[var(--text-3)] focus:border-brand/60";

function describeAuthError(cause: unknown): string {
  // 401 INVALID_CREDENTIALS / 423 ACCOUNT_LOCKED / 409 LOGIN_NAME_TAKEN 的中文
  // 文案由后端给出（例如「账号或密码错误」「15 分钟」），这里原样展示不覆盖。
  if (cause instanceof ApiError) return cause.message || "操作失败，请稍后重试";
  if (cause instanceof TypeError) return "网络错误，请稍后重试";
  return "操作失败，请稍后重试";
}

export default function Login() {
  const navigate = useNavigate();
  const location = useLocation();
  const token = useSessionToken();

  const state = location.state as { from?: string; invite?: string } | null;
  const returnTo = state?.from && state.from.startsWith("/") ? state.from : APP_ROUTES.me;

  // 邀请链接 `/login?invite=CODE` 预填邀请码（兼容通过 state.invite 跳转），
  // 初始化后立即转大写，与后端归一化规则保持一致。
  const [inviteCode, setInviteCode] = useState(() => {
    const fromQuery = new URLSearchParams(location.search).get("invite");
    return normalizeInviteCode(fromQuery ?? state?.invite ?? "");
  });
  const [tab, setTab] = useState<Tab>("login");
  const [nickname, setNickname] = useState("");
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [walletError, setWalletError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) return;

    const account = username.trim();
    if (!account) {
      setError("请输入账号");
      return;
    }
    if (!password) {
      setError("请输入密码");
      return;
    }
    if (tab === "register") {
      if (password.length < 8) {
        setError("密码长度需在 8-64 位之间");
        return;
      }
      if (password !== confirmPassword) {
        setError("两次输入的密码不一致");
        return;
      }
      if (!isValidInviteCodeFormat(inviteCode)) {
        setError("邀请码格式不正确，请输入 4-16 位字母或数字");
        return;
      }
    }

    setPending(true);
    setError(null);
    try {
      const session =
        tab === "register"
          ? await registerAccount(account, password, nickname, inviteCode)
          : await loginWithPassword(account, password);
      saveSession(session);
      if (session.mustChangePassword) {
        navigate(APP_ROUTES.changePassword, { replace: true });
        return;
      }
      navigate(returnTo, { replace: true });
    } catch (cause) {
      setError(describeAuthError(cause));
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="min-h-screen px-3 pb-10 pt-4">
      <header className="mb-4 flex items-center justify-between">
        <Link
          to={returnTo}
          aria-label="返回"
          className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-lg leading-none text-[var(--text-2)] shadow-[var(--shadow-card)]"
        >
          ‹
        </Link>
        <h1 className="text-base font-semibold">登录 / 注册</h1>
        <span className="w-8" />
      </header>

      <section
        className="rounded-2xl px-5 py-5 text-white shadow-[var(--shadow-card)]"
        style={{ background: "var(--brand-gradient)" }}
      >
        <p className="text-[11px] opacity-80">欢迎回到 TideMall</p>
        <p className="mt-1 text-xl font-semibold">登录后同步订单、优惠券与积分</p>
        <p className="mt-2 text-[11px] leading-5 opacity-80">
          支持钱包签名与账号密码登录，没有账号可直接注册。
        </p>
      </section>

      <div className="mt-3 grid grid-cols-3 gap-1 rounded-full bg-white p-1 shadow-[var(--shadow-card)]">
        {(
          [
            { key: "wallet", label: "钱包登录" },
            { key: "login", label: "账号密码" },
            { key: "register", label: "注册" },
          ] as const
        ).map((item) => (
          <button
            key={item.key}
            type="button"
            onClick={() => {
              setTab(item.key);
              setError(null);
              setWalletError(null);
            }}
            aria-pressed={tab === item.key}
            className={`rounded-full py-2 text-xs font-medium transition-colors ${
              tab === item.key
                ? "bg-brand-gradient text-white shadow-sm"
                : "text-[var(--text-2)]"
            }`}
          >
            {item.label}
          </button>
        ))}
      </div>

      {tab === "wallet" ? (
        <section className="mt-3 rounded-2xl bg-white p-5 shadow-[var(--shadow-card)]">
          <h2 className="text-sm font-semibold">钱包登录</h2>
          <p className="mt-2 text-[11px] leading-5 text-[var(--text-2)]">
            连接钱包并签名即可登录，只做身份验证，不发起链上交易、不消耗 Gas。已注册的账号也可在「账号密码」Tab 登录。
          </p>
          <label className="mt-4 block text-xs text-[var(--text-2)]">
            邀请码（选填）
            <input
              type="text"
              value={inviteCode}
              onChange={(event) => setInviteCode(event.target.value.toUpperCase())}
              autoCapitalize="characters"
              autoComplete="off"
              spellCheck={false}
              maxLength={16}
              placeholder="填写邀请人邀请码，可不填"
              className={inputClass}
            />
          </label>
          <p className="mt-1 text-[10px] leading-4 text-[var(--text-3)]">
            首次通过钱包登录会自动注册，填写邀请码可绑定邀请人。
          </p>
          <div className="mt-4 flex justify-center">
            <WalletButton inviteCode={inviteCode} onError={setWalletError} />
          </div>
          {walletError ? (
            <p role="alert" className="mt-3 rounded-xl bg-red-50 px-3 py-2 text-[11px] leading-5 text-red-500">
              {walletError}
            </p>
          ) : null}
          {token ? (
            <p role="status" className="mt-4 text-center text-[11px] text-[var(--text-2)]">
              已登录，
              <Link to={returnTo} className="text-brand underline">
                返回
              </Link>
            </p>
          ) : null}
        </section>
      ) : (
        <form
          onSubmit={(event) => void handleSubmit(event)}
          className="mt-3 rounded-2xl bg-white p-5 shadow-[var(--shadow-card)]"
          noValidate
        >
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold">
              {tab === "register" ? "注册新账号" : "账号密码登录"}
            </h2>
            <span className="text-[10px] text-[var(--text-3)]">
              {tab === "register" ? "注册成功后自动登录" : "使用已有账号"}
            </span>
          </div>

          {tab === "register" ? (
            <label className="mt-4 block text-xs text-[var(--text-2)]">
              昵称（可选）
              <input
                type="text"
                value={nickname}
                onChange={(event) => setNickname(event.target.value)}
                autoComplete="nickname"
                placeholder="用于「我的」页展示，可留空"
                maxLength={40}
                className={inputClass}
              />
            </label>
          ) : null}

          {tab === "register" ? (
            <>
              <label className="mt-4 block text-xs text-[var(--text-2)]">
                邀请码（选填）
                <input
                  type="text"
                  value={inviteCode}
                  onChange={(event) => setInviteCode(event.target.value.toUpperCase())}
                  autoCapitalize="characters"
                  autoComplete="off"
                  spellCheck={false}
                  maxLength={16}
                  placeholder="填写邀请人邀请码，可不填"
                  className={inputClass}
                />
              </label>
              <p className="mt-1 text-[10px] leading-4 text-[var(--text-3)]">{INVITE_CODE_HINT}</p>
            </>
          ) : null}

          <label className="mt-4 block text-xs text-[var(--text-2)]">
            账号
            <input
              type="text"
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              autoComplete="username"
              autoCapitalize="none"
              spellCheck={false}
              placeholder="请输入账号"
              className={inputClass}
            />
          </label>
          {tab === "register" ? (
            <p className="mt-1 text-[10px] leading-4 text-[var(--text-3)]">{USERNAME_HINT}</p>
          ) : null}

          <label className="mt-4 block text-xs text-[var(--text-2)]">
            密码
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete={tab === "register" ? "new-password" : "current-password"}
              placeholder={tab === "register" ? "8-64 位密码" : "请输入密码"}
              className={inputClass}
            />
          </label>

          {tab === "register" ? (
            <label className="mt-4 block text-xs text-[var(--text-2)]">
              确认密码
              <input
                type="password"
                value={confirmPassword}
                onChange={(event) => setConfirmPassword(event.target.value)}
                autoComplete="new-password"
                placeholder="请再次输入密码"
                className={inputClass}
              />
            </label>
          ) : null}

          {error ? (
            <p role="alert" className="mt-4 rounded-xl bg-red-50 px-3 py-2 text-[11px] leading-5 text-red-500">
              {error}
            </p>
          ) : null}

          <button
            type="submit"
            disabled={pending}
            className="mt-5 w-full rounded-full bg-brand-gradient py-3 text-sm font-semibold text-white shadow-sm disabled:opacity-50"
          >
            {pending
              ? tab === "register"
                ? "注册中…"
                : "登录中…"
              : tab === "register"
                ? "注册并登录"
                : "登录"}
          </button>

          <p className="mt-3 text-center text-[11px] text-[var(--text-3)]">
            {tab === "register" ? "已有账号？" : "还没有账号？"}
            <button
              type="button"
              onClick={() => {
                setTab(tab === "register" ? "login" : "register");
                setError(null);
                setConfirmPassword("");
              }}
              className="ml-1 text-brand underline"
            >
              {tab === "register" ? "去登录" : "立即注册"}
            </button>
          </p>
        </form>
      )}

      <p className="mt-3 px-1 text-center text-[10px] leading-5 text-[var(--text-3)]">
        账号密码仅用于登录 TideMall，平台不会索要私钥或助记词。
      </p>
    </div>
  );
}
