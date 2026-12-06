import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
});

test("admin console loads dashboard and review modules", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("平台后台", { exact: true }).first()).toBeVisible();
  await expect(page.getByRole("heading", { name: "营销运营" })).toBeVisible();
  await expect(page.getByRole("tab", { name: "首页楼层" })).toBeVisible();

  await page.getByRole("menuitem", { name: "商户审核" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "商户审核" })).toBeVisible();
  await expect(page.getByRole("table")).toBeVisible();

  await page.getByRole("menuitem", { name: "类目管理" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "类目管理" })).toBeVisible();

  await page.getByRole("menuitem", { name: "营销运营" }).click();
  await expect(page.getByRole("heading", { name: "营销运营" })).toBeVisible();
  await expect(page.getByRole("tab", { name: "首页楼层" })).toBeVisible();
});
