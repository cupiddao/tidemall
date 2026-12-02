import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
});

test("admin can create and edit an attribute template with category select", async ({ page }) => {
  const suffix = Date.now().toString(36).slice(-5);
  const name = `E2E 属性 ${suffix}`;
  const renamed = `${name} 已改`;

  await page.goto("/");
  await page.getByRole("menuitem", { name: "属性模板" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "属性模板" })).toBeVisible();

  await page.getByRole("button", { name: "新建属性" }).click();
  await page.getByLabel("属性名").fill(name);
  const categorySelect = page.getByRole("combobox", { name: "类目" });
  await categorySelect.click();
  await categorySelect.fill("数码");
  await categorySelect.press("Enter");
  await page.getByLabel("选项（逗号分隔，SELECT 类型使用）").fill("黑色,白色");
  await page.getByRole("button", { name: /确\s*定/ }).click();
  await expect(page.getByRole("cell", { name })).toBeVisible();
  await expect(page.getByRole("row", { name: new RegExp(name) })).toContainText("数码");

  const row = page.getByRole("row", { name: new RegExp(name) });
  await row.getByRole("button", { name: /编\s*辑/ }).click();
  await page.getByLabel("属性名").fill(renamed);
  await page.getByRole("button", { name: /确\s*定/ }).click();
  await expect(page.getByRole("cell", { name: renamed })).toBeVisible();
});
