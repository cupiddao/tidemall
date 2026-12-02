import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
});

test("admin can create, edit and delete a leaf category", async ({ page }) => {
  const suffix = Date.now().toString(36).slice(-5);
  const name = `E2E 类目 ${suffix}`;
  const renamed = `${name} 已改`;

  await page.goto("/");
  await page.getByRole("menuitem", { name: "类目管理" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "类目管理" })).toBeVisible();

  await page.getByRole("button", { name: "新建类目" }).click();
  await page.getByLabel("名称").fill(name);
  await page.getByRole("button", { name: /确\s*定/ }).click();
  await expect(page.getByRole("cell", { name })).toBeVisible();

  const row = page.getByRole("row", { name: new RegExp(name) });
  await row.getByRole("button", { name: /编\s*辑/ }).click();
  await page.getByLabel("名称").fill(renamed);
  await page.getByRole("button", { name: /确\s*定/ }).click();
  await expect(page.getByRole("cell", { name: renamed })).toBeVisible();

  await page.getByRole("row", { name: new RegExp(renamed) }).getByRole("button", { name: /删\s*除/ }).click();
  const dialog = page.getByRole("dialog", { name: /确认删除类目/ });
  await dialog.getByRole("button", { name: /删\s*除/ }).click();
  await expect(page.getByRole("cell", { name: renamed })).toHaveCount(0);
});
