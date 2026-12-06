import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
});

test("admin can filter product review and attribute lists", async ({ page }) => {
  await page.goto("/");

  await page.getByRole("menuitem", { name: "商品审核" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "商品审核" })).toBeVisible();
  await page.locator(".ant-select").filter({ hasText: "待审核" }).click();
  await page.getByTitle("已上架").click();
  await page.getByPlaceholder("搜索商品标题/副标题").fill("Sonic");
  await page.getByRole("button", { name: "search" }).click();
  await expect(page.getByRole("cell", { name: "Sonic 降噪耳机" }).first()).toBeVisible();

  await page.getByRole("menuitem", { name: "属性模板" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "属性模板" })).toBeVisible();
  await page.getByPlaceholder("搜索属性名").fill("E2E 属性");
  await page.getByRole("button", { name: "search" }).click();
  await expect(page.getByRole("cell", { name: /E2E 属性/ }).first()).toBeVisible();
});

