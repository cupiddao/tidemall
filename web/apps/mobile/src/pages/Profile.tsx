import { Link } from "react-router-dom";
import { shortenAddress } from "@tidemall/shared";
import { useAccount } from "wagmi";
import { APP_ROUTES } from "../components/appRoutes";
import { PROFILE_MENU, isProfileEntryEnabled } from "../components/profileMenu";
import { WalletButton } from "../components/WalletButton";
import { getStoredWallet, useSessionNickname, useSessionToken } from "../lib/session";

const ORDER_SHORTCUTS = [
  { label: "待付款", status: "AWAITING_PAYMENT" },
  { label: "待发货", status: "PAID" },
  { label: "待收货", status: "SHIPPED" },
  { label: "售后", status: "AFTER_SALE" },
] as const;

export default function Profile() {
  const token = useSessionToken();
  const nickname = useSessionNickname();
  const { address } = useAccount();
  const wallet = address ?? getStoredWallet();
  const loggedIn = Boolean(token);

  // 钱包用户展示钱包地址；纯账号密码用户没有钱包，展示昵称或账号兜底，
  // 这里绝不能渲染空白地址。
  const accountLabel = wallet ?? (nickname || (loggedIn ? "已登录账号" : "未连接钱包"));
  const accountKind = wallet ? "钱包账号" : "账号";

  return (
    <div className="px-3 pt-6">
      <div className="fintech-hero rounded-2xl px-5 py-6 text-white shadow-[var(--shadow-soft)]">
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0">
            <p className="text-xs opacity-80">{loggedIn ? accountKind : "未登录"}</p>
            <p className="mt-1 truncate text-lg font-semibold">
              {wallet ? shortenAddress(wallet) : accountLabel}
            </p>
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
            <WalletButton />
          </div>
        </div>
        <p className="mt-4 text-[11px] opacity-80">
          {loggedIn
            ? wallet
              ? "已通过钱包签名登录，订单与优惠券状态实时同步"
              : "已通过账号密码登录，订单与优惠券状态实时同步"
            : "支持钱包签名或账号密码登录，不触发链上交易，不消耗 Gas"}
        </p>
      </div>

      <div className="mt-3 grid grid-cols-5 rounded-2xl bg-white py-4 text-center">
        {ORDER_SHORTCUTS.map((shortcut) => (
          <Link
            key={shortcut.label}
            to={`${APP_ROUTES.orders}?status=${shortcut.status}`}
            className="text-xs text-[var(--text-2)]"
          >
            {shortcut.label}
          </Link>
        ))}
        <Link to={APP_ROUTES.pointsOrders} className="text-xs text-[var(--text-2)]">
          积分订单
        </Link>
      </div>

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
