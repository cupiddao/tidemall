import { useState } from "react";
import { useAccount, useConnect, useSignMessage } from "wagmi";
import { ApiError, shortenAddress } from "@tidemall/shared";
import { api, saveSession, type Session } from "../lib/api";
import { normalizeInviteCode } from "../lib/referral";
import { useSessionToken } from "../lib/session";
import { useSignOut } from "./useSignOut";

interface NonceResponse {
  nonce: string;
  message: string;
  expiresAt: string;
}

const NO_WALLET_MESSAGE =
  "未检测到浏览器钱包：请安装 MetaMask 等钱包插件，或用手机钱包 App 的 DApp 浏览器打开本页；也可以改用账号密码登录。";

/** 浏览器里是否有注入式钱包（MetaMask / OKX / TokenPocket 等）。 */
function hasInjectedWallet(): boolean {
  if (typeof window === "undefined") return false;
  const injected = (window as unknown as { ethereum?: { request?: unknown } }).ethereum;
  return Boolean(injected && typeof injected.request === "function");
}

function describeLoginError(cause: unknown): string {
  // 422 INVITE_CODE_INVALID 的 message（如「邀请码无效」）由后端给出，原样展示。
  if (cause instanceof ApiError && cause.code === "INVITE_CODE_INVALID") {
    return cause.message || "邀请码无效";
  }
  const message = cause instanceof Error ? cause.message : "";
  if (/provider not found|no provider|provider undefined|未检测到浏览器钱包/i.test(message)) {
    return NO_WALLET_MESSAGE;
  }
  if (/user rejected|user denied|rejected the request/i.test(message)) return "你取消了签名，可重新连接";
  if (/insufficient funds/i.test(message)) return "钱包余额不足，无法完成签名";
  if (/already pending/i.test(message)) return "钱包中有未完成的请求，请先在钱包内处理";
  if (/network|fetch|timeout|failed to fetch/i.test(message)) return "网络错误，请稍后重试";
  return message || "登录失败，请重试";
}

export function WalletButton({
  compact = false,
  inviteCode,
  onError,
}: {
  compact?: boolean;
  /** 可选邀请码，仅首次通过钱包登录自动注册时生效；老用户会被后端忽略。 */
  inviteCode?: string;
  /** 登录失败时回调（登录页用来展示更醒目的错误提示）。 */
  onError?: (message: string) => void;
}) {
  const { address, isConnected, chainId } = useAccount();
  const { connectors, connectAsync } = useConnect();
  const { signMessageAsync } = useSignMessage();
  const { signOut, pending: signingOut } = useSignOut();
  const token = useSessionToken();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function login() {
    setBusy(true);
    setError(null);
    try {
      let account = address;
      if (!isConnected) {
        if (!hasInjectedWallet()) throw new Error(NO_WALLET_MESSAGE);
        const connector = connectors[0];
        if (!connector) throw new Error(NO_WALLET_MESSAGE);
        const result = await connectAsync({ connector });
        account = result.accounts[0];
      }
      if (!account) throw new Error("钱包未返回地址");
      const nonce = await api.post<NonceResponse>("/auth/nonce", { address: account, chainId: chainId ?? 56 });
      const signature = await signMessageAsync({ message: nonce.message });
      const normalizedInviteCode = normalizeInviteCode(inviteCode ?? "");
      const session = await api.post<Session>("/auth/verify", {
        address: account,
        chainId: chainId ?? 56,
        signature,
        nonce: nonce.nonce,
        deviceId: "web",
        ...(normalizedInviteCode ? { inviteCode: normalizedInviteCode } : {}),
      });
      saveSession(session);
    } catch (cause) {
      const message = describeLoginError(cause);
      setError(message);
      onError?.(message);
    } finally {
      setBusy(false);
    }
  }

  if (isConnected && address) {
    if (token) {
      return (
        <div className="flex flex-col items-end gap-1">
          <button
            type="button"
            onClick={() => void signOut()}
            disabled={signingOut}
            title="断开钱包并退出登录"
            aria-label="断开钱包并退出登录"
            className={`rounded-full bg-white px-3 py-1.5 text-xs font-medium text-brand shadow-sm disabled:opacity-60 ${
              compact ? "" : "px-4 py-2 text-sm"
            }`}
          >
            {signingOut ? "退出中…" : shortenAddress(address)}
          </button>
          {error ? <span className="max-w-[240px] rounded-lg bg-red-50 px-2 py-1 text-right text-[10px] leading-4 text-red-500">{error}</span> : null}
        </div>
      );
    }

    // Wallet is connected but there is no buyer session (e.g. the signature step
    // was cancelled). Offer the signature login again without forcing a reconnect.
    return (
      <div className="flex flex-col items-end gap-1">
        <button
          type="button"
          onClick={login}
          disabled={busy || signingOut}
          className={`rounded-full bg-white font-medium text-brand shadow-sm ring-1 ring-brand/10 disabled:opacity-60 ${
            compact ? "px-3 py-1.5 text-xs" : "px-4 py-2 text-sm"
          }`}
        >
          {busy ? "签名中…" : "签名登录"}
        </button>
        <button
          type="button"
          onClick={() => void signOut({ disconnectWallet: true })}
          disabled={signingOut || busy}
          className="text-[10px] opacity-70 underline disabled:opacity-40"
        >
          断开 {shortenAddress(address)}
        </button>
        {error ? <span className="max-w-[240px] rounded-lg bg-red-50 px-2 py-1 text-right text-[10px] leading-4 text-red-500">{error}</span> : null}
      </div>
    );
  }

  return (
    <div className="flex flex-col items-end gap-1">
      <button
        type="button"
        onClick={login}
        disabled={busy}
        className={`rounded-full bg-white font-medium text-brand shadow-sm ring-1 ring-brand/10 disabled:opacity-60 ${
          compact ? "px-3 py-1.5 text-xs" : "px-4 py-2 text-sm"
        }`}
      >
        {busy ? "签名中…" : "连接钱包"}
      </button>
      {error ? <span className="max-w-[240px] rounded-lg bg-red-50 px-2 py-1 text-right text-[10px] leading-4 text-red-500">{error}</span> : null}
    </div>
  );
}
