import { expect, test } from "@playwright/test";
import { login } from "./auth";

const MOBILE_API = process.env.E2E_MOBILE_API ?? "http://localhost:8081/api/app/v1";

test("mobile session refreshes an expired access token", async ({ page }) => {
  const session = await login(MOBILE_API, 56);
  await page.addInitScript((stored) => {
    localStorage.setItem("tidemall.accessToken", "expired-access-token");
    localStorage.setItem("tidemall.refreshToken", stored.refreshToken);
    localStorage.setItem("tidemall.wallet", stored.wallet);
    localStorage.setItem("tidemall.sessionExpiresAt", String(Date.now() - 1000));
  }, { refreshToken: session.refreshToken, wallet: session.user.wallet });

  await page.goto("/orders");
  await expect(page.getByText("我的订单", { exact: true })).toBeVisible();
  await expect.poll(
    () => page.evaluate(() => localStorage.getItem("tidemall.accessToken")),
    { timeout: 10_000 },
  ).not.toBe("expired-access-token");
});
