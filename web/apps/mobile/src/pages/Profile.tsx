import { Link } from "react-router-dom";
import { APP_ROUTES } from "../components/appRoutes";
import { PROFILE_MENU, isProfileEntryEnabled } from "../components/profileMenu";
import { useSessionNickname, useSessionToken, useSessionUserNo } from "../lib/session";

export default function Profile() {
  const token = useSessionToken();
  const nickname = useSessionNickname();
  const userNo = useSessionUserNo();
  const loggedIn = Boolean(token);
  const accountLabel = nickname || (loggedIn ? "已登录账号" : "未登录");
  const accountKind = "账号";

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
