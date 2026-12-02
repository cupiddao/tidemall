import { describe, expect, it } from "vitest";
import { matchRoutes } from "react-router-dom";
import { APP_ROUTE_PATHS } from "./appRoutes";
import { PROFILE_MENU, isProfileEntryEnabled } from "./profileMenu";

const routeObjects = APP_ROUTE_PATHS.map((path) => ({ path }));

describe("profile menu", () => {
  it("never links back to the profile page itself", () => {
    for (const entry of PROFILE_MENU) {
      expect(entry.to).not.toBe("/me");
    }
  });

  it("points every enabled entry at a reachable route", () => {
    const enabled = PROFILE_MENU.filter(isProfileEntryEnabled);

    expect(enabled.map((entry) => entry.label)).toEqual([
      "我的订单",
      "优惠券",
      "邀请好友",
      "申请成为商户",
      "修改登录密码",
      "帮助与客服",
      "支付密码",
      "设置",
    ]);

    for (const entry of enabled) {
      const target = entry.to.split("?")[0];
      expect(matchRoutes(routeObjects, target), `${entry.label} -> ${entry.to}`).not.toBeNull();
    }
  });

  it("keeps unsupported features disabled instead of faking a page", () => {
    const disabled = PROFILE_MENU.filter((entry) => !isProfileEntryEnabled(entry));

    expect(disabled.map((entry) => entry.label)).toEqual(["收货地址"]);
    for (const entry of disabled) {
      expect(entry.to).toBeNull();
      expect(entry.unavailableReason).toBe("暂未开放");
    }
  });
});
