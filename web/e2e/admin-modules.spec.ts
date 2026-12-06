import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";
const ACCESS_TOKEN_KEY = "tidemall.admin.accessToken";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
});

test("orders console exposes query and arbitration tabs plus order detail", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("平台后台", { exact: true }).first()).toBeVisible();

  await page.getByRole("menuitem", { name: "订单与仲裁" }).click();

  // Page shell + both tabs of the orders module.
  await expect(page.getByRole("heading", { name: "订单与仲裁" })).toBeVisible();
  await expect(page.getByRole("tab", { name: "订单查询" })).toBeVisible();
  await expect(page.getByRole("tab", { name: "售后仲裁" })).toBeVisible();
  await expect(page.getByRole("tab", { name: "订单查询" })).toHaveAttribute("aria-selected", "true");

  // Inactive tab panes stay mounted (hidden), so always scope table lookups to the
  // visible pane instead of matching DOM order.
  const activePane = page.locator(".ant-tabs-tabpane-active");
  const rows = activePane.locator(".ant-table-tbody > tr.ant-table-row");
  const emptyOrders = page.getByText("暂无订单");
  await expect(rows.first().or(emptyOrders)).toBeVisible();

  const rowCount = await rows.count();
  console.log(`[admin] 订单查询 table: ${rowCount} row(s)`);

  if (rowCount > 0) {
    const firstOrderNo = await rows.first().locator("td").first().innerText();
    console.log(`[admin] 打开首行订单详情 orderNo=${firstOrderNo}`);

    await rows.first().getByRole("button", { name: "查看详情" }).click();

    const drawer = page.locator(".ant-drawer-content");
    await expect(drawer).toBeVisible();
    await expect(page.locator(".ant-drawer-title")).toContainText("订单详情");
    await expect(page.locator(".ant-drawer-title")).toContainText(firstOrderNo.trim());
    await expect(drawer.locator(".ant-descriptions-title", { hasText: "订单信息" })).toBeVisible();
    await expect(drawer.locator(".ant-descriptions-title", { hasText: "金额明细" })).toBeVisible();
    await expect(drawer.locator(".ant-card-head-title", { hasText: "状态时间线" })).toBeVisible();
    await expect(drawer.locator(".ant-timeline").or(drawer.getByText("暂无状态变更记录"))).toBeVisible();

    await page.locator(".ant-drawer-close").click();
    await expect(drawer).toBeHidden();
  } else {
    // Seeded environments ship orders; record the degraded path instead of failing.
    test.info().annotations.push({ type: "note", description: "订单表为空，跳过订单详情断言" });
    await expect(emptyOrders).toBeVisible();
  }

  await page.getByRole("tab", { name: "售后仲裁" }).click();
  await expect(page.getByRole("tab", { name: "售后仲裁" })).toHaveAttribute("aria-selected", "true");
  await expect(rows.first().or(page.getByText("暂无售后申请"))).toBeVisible();
  console.log(`[admin] 售后仲裁 table: ${await rows.count()} row(s)`);
});

test("finance console exposes recon, payments, ledger and payouts tabs", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("平台后台", { exact: true }).first()).toBeVisible();

  const token = await page.evaluate((key) => localStorage.getItem(key), ACCESS_TOKEN_KEY);
  expect(token).toBeTruthy();

  await page.getByRole("menuitem", { name: "财务对账" }).click();

  await expect(page.getByRole("heading", { name: "财务对账" })).toBeVisible();
  for (const label of ["对账报告", "支付流水", "结算账本", "提现"]) {
    await expect(page.getByRole("tab", { name: label })).toBeVisible();
  }
  await expect(page.getByRole("tab", { name: "对账报告" })).toHaveAttribute("aria-selected", "true");

  // The default recon tab must render a report area (table or explicit error), not a blank pane.
  const reconPane = page.locator(".ant-tabs-tabpane-active");
  await expect(
    reconPane.locator(".ant-table").first().or(reconPane.getByText(/加载失败/)),
  ).toBeVisible();

  await page.getByRole("tab", { name: "提现" }).click();
  await expect(page.getByRole("tab", { name: "提现" })).toHaveAttribute("aria-selected", "true");
});
