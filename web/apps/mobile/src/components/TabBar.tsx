import { NavLink } from "react-router-dom";
import type { ReactNode } from "react";

interface Tab {
  to: string;
  label: string;
  icon: ReactNode;
}

function HomeIcon() {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="h-[19px] w-[19px]">
      <path d="m3.5 10.5 8.5-7 8.5 7" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M5.5 9.5V20h13V9.5" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M9.5 20v-5.5h5V20" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

function GridIcon() {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="h-[19px] w-[19px]">
      <rect x="4" y="4" width="6.5" height="6.5" rx="1.8" />
      <rect x="13.5" y="4" width="6.5" height="6.5" rx="1.8" />
      <rect x="4" y="13.5" width="6.5" height="6.5" rx="1.8" />
      <rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.8" />
    </svg>
  );
}

function CoinIcon() {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="h-[19px] w-[19px]">
      <circle cx="12" cy="12" r="7.5" />
      <path d="M12 8.2v7.6M9.6 9.9h3.6a2 2 0 0 1 0 4h-3.3" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

function BagIcon() {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="h-[19px] w-[19px]">
      <path d="M5.5 8.5h13l-1 11.5h-11l-1-11.5Z" strokeLinejoin="round" />
      <path d="M9 8.5V7a3 3 0 0 1 6 0v1.5" strokeLinecap="round" />
    </svg>
  );
}

function UserIcon() {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" className="h-[19px] w-[19px]">
      <circle cx="12" cy="8" r="3.4" />
      <path d="M5 20c.5-3.5 3-5.5 7-5.5s6.5 2 7 5.5" strokeLinecap="round" />
    </svg>
  );
}

const tabs: Tab[] = [
  { to: "/", label: "首页", icon: <HomeIcon /> },
  { to: "/category", label: "分类", icon: <GridIcon /> },
  { to: "/points", label: "积分", icon: <CoinIcon /> },
  { to: "/cart", label: "购物车", icon: <BagIcon /> },
  { to: "/me", label: "我的", icon: <UserIcon /> },
];

export function TabBar() {
  return (
    <nav
      className="fixed inset-x-0 bottom-0 z-20 border-t border-[var(--line)] bg-white/92 shadow-[0_-8px_24px_rgba(10,39,64,0.08)] backdrop-blur-xl"
      style={{ paddingBottom: "var(--safe-bottom)" }}
    >
      <ul className="flex h-[var(--tabbar-h)] items-stretch px-2">
        {tabs.map((tab) => (
          <li key={tab.to} className="flex-1">
            <NavLink
              to={tab.to}
              end={tab.to === "/"}
              className={({ isActive }) =>
                `group flex h-full flex-col items-center justify-center gap-0.5 text-[10px] transition-colors ${
                  isActive ? "font-semibold text-brand" : "text-[#6d7f96]"
                }`
              }
            >
              {({ isActive }) => (
                <>
                  <span
                    className={`flex h-7 w-7 items-center justify-center rounded-full transition-all duration-300 ${
                      isActive
                        ? "bg-brand-gradient text-white shadow-[0_5px_14px_rgba(15,111,143,0.32)]"
                        : "bg-transparent"
                    }`}
                  >
                    {tab.icon}
                  </span>
                  <span className="leading-none">{tab.label}</span>
                </>
              )}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  );
}
