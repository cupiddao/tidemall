import { expect, test } from "@playwright/test";
import { login } from "./auth";

const ADMIN_API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";

test("admin session refreshes an expired access token", async ({ page }) => {
  const session = await login(ADMIN_API, 97);
  await page.addInitScript((stored) => {
    localStorage.setItem("tidemall.admin.accessToken", "expired-access-token");
    localStorage.setItem("tidemall.admin.refreshToken", stored.refreshToken);
    localStorage.setItem("tidemall.admin.sessionExpiresAt", String(Date.now() - 1000));
  }, { refreshToken: session.refreshToken });

  await page.goto("/");
  await expect(page.getByRole("heading", { name: "营销运营" })).toBeVisible();
  const token = await page.evaluate(() => localStorage.getItem("tidemall.admin.accessToken"));
  expect(token).not.toBe("expired-access-token");
});
