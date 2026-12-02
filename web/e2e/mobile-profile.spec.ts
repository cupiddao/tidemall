import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_MOBILE_API ?? "http://localhost:8081/api/app/v1";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 56);
  await page.addInitScript(
    (tokens) => {
      localStorage.setItem("tidemall.accessToken", tokens.accessToken);
      localStorage.setItem("tidemall.refreshToken", tokens.refreshToken);
      localStorage.setItem("tidemall.wallet", tokens.wallet);
    },
    { accessToken: session.accessToken, refreshToken: session.refreshToken, wallet: session.user.wallet },
  );
});

test("profile menu navigates to help and settings while unimplemented rows stay inert", async ({ page }) => {
  await page.goto("/me");

  // Signed-in shell: the profile header shows the wallet session, not the anonymous copy.
  await expect(page.getByText("钱包账号")).toBeVisible();
  await expect(page.getByText("已通过钱包签名登录，订单与优惠券状态实时同步")).toBeVisible();

  // 收货地址 has no backend yet: it must render as an inert row.
  const addressRow = page.locator('[aria-disabled="true"]', { hasText: "收货地址" });
  await expect(addressRow).toBeVisible();
  await expect(addressRow).toHaveAttribute("aria-disabled", "true");
  await expect(addressRow).toContainText("暂未开放");
  await expect(page.getByRole("link", { name: "收货地址" })).toHaveCount(0);
  await addressRow.click();
  await expect(page).toHaveURL(/\/me$/);

  // Merchant onboarding is a real page even when the wallet already owns a merchant.
  await page.getByRole("link", { name: "申请成为商户" }).click();
  await expect(page).toHaveURL(/\/merchant-apply$/);
  await expect(page.getByRole("heading", { name: "商户入驻" })).toBeVisible();
  await page.getByRole("link", { name: /返回/ }).click();
  await expect(page).toHaveURL(/\/me$/);

  // Help & support.
  await page.getByRole("link", { name: "帮助与客服" }).click();
  await expect(page).toHaveURL(/\/help$/);
  await expect(page.getByRole("heading", { name: "帮助与客服" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "常见问题" })).toBeVisible();
  await expect(page.getByText("支持哪些支付方式？")).toBeVisible();

  // Back to /me through the in-page back link, not a hard navigation.
  await page.getByRole("link", { name: /返回/ }).click();
  await expect(page).toHaveURL(/\/me$/);
  await expect(page.getByRole("link", { name: "我的订单" })).toBeVisible();

  // Settings. Menu rows expose the chevron as part of the accessible name ("设置 ›").
  await page.getByRole("link", { name: /^设置/ }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("heading", { name: "设置" })).toBeVisible();
  await expect(page.getByText("已登录")).toBeVisible();

  const signOut = page.getByRole("button", { name: "退出登录" });
  await expect(signOut).toBeVisible();
  await expect(signOut).toBeEnabled();
});
