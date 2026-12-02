import type { AppRoutePath } from "./appRoutes";

export interface ProfileMenuEntry {
  label: string;
  /** `null` means the feature has no page and no backend support yet. */
  to: AppRoutePath | null;
  /** Shown as a badge on disabled rows. */
  unavailableReason?: string;
  /** Optional honest explanation for disabled rows. */
  hint?: string;
}

/**
 * Profile ("我的") menu. Every entry either points at a real route or is
 * rendered as a visibly disabled row — no links back to `/me`, no fake pages.
 *
 * 收货地址 stays disabled until the backend exposes an address-book API; the
 * checkout page collects a shipping address inline today.
 */
export const PROFILE_MENU: readonly ProfileMenuEntry[] = [
  { label: "我的订单", to: "/orders" },
  { label: "优惠券", to: "/coupons" },
  { label: "邀请好友", to: "/invite" },
  {
    label: "收货地址",
    to: null,
    unavailableReason: "暂未开放",
    hint: "结算时可直接填写收货信息",
  },
  { label: "申请成为商户", to: "/merchant-apply" },
  { label: "修改登录密码", to: "/change-password" },
  { label: "帮助与客服", to: "/help" },
  { label: "支付密码", to: "/payment-password" },
  { label: "设置", to: "/settings" },
];

export function isProfileEntryEnabled(entry: ProfileMenuEntry): entry is ProfileMenuEntry & { to: AppRoutePath } {
  return entry.to !== null;
}
