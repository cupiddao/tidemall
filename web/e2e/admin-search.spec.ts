import { expect, test } from "@playwright/test";
import { generatePrivateKey } from "viem/accounts";
import { e2eAccount, login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";
const MOBILE_API = process.env.E2E_MOBILE_API ?? "http://localhost:8081/api/app/v1";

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

test("admin can inspect and update merchant commission", async ({ page }) => {
  const session = await login(API, 97);
  let pending = await fetch(`${API}/merchants?status=PENDING&page=1&size=20`, {
    headers: { authorization: `Bearer ${session.accessToken}` },
  }).then((response) => response.json());
  let merchant = pending.data.items[0];
  if (!merchant) {
    const key = generatePrivateKey();
    const applicant = await login(MOBILE_API, 56, key);
    const suffix = Date.now().toString(36).slice(-6);
    const applied = await fetch(`${MOBILE_API}/merchant-application`, {
      method: "POST",
      headers: {
        authorization: `Bearer ${applicant.accessToken}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({
        name: `E2E 佣金商户 ${suffix}`,
        slug: `e2e-commission-${suffix}`,
        type: "INDIVIDUAL",
        payoutAddress: e2eAccount(key).address,
      }),
    }).then((response) => response.json());
    merchant = applied.data;
  }
  expect(merchant, "a merchant is required for the commission test").toBeTruthy();

  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
  await page.goto("/");
  await page.getByRole("menuitem", { name: "商户审核" }).click();
  const row = page.getByRole("row", { name: new RegExp(merchant.name) });
  await row.getByRole("button", { name: "设置佣金" }).click();
  await expect(page.getByRole("dialog", { name: new RegExp(`设置“${merchant.name}”的佣金`) })).toBeVisible();
  await page.getByRole("button", { name: /取\s*消/ }).click();

  const updated = await fetch(`${API}/merchants/${merchant.id}/commission`, {
    method: "PUT",
    headers: {
      authorization: `Bearer ${session.accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ commissionBps: 650 }),
  });
  expect(updated.ok).toBeTruthy();
  const info = await fetch(`${API}/merchants/${merchant.id}/commission`, {
    headers: { authorization: `Bearer ${session.accessToken}` },
  }).then((response) => response.json());
  expect(info.data.merchant.commissionBps).toBe(650);
});
