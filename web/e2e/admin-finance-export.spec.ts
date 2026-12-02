import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";
const BUYER_WALLET = "0xf39fd6e51aad88f6f4ce6ab8827279cfffb92266";

test.beforeEach(async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((token) => {
    localStorage.setItem("tidemall.admin.accessToken", token);
  }, session.accessToken);
});

test("admin can query orders by buyer wallet and export finance CSV", async ({ page, request }) => {
  const session = await login(API, 97);
  const orders = await request.get(`${API}/orders?walletAddress=${BUYER_WALLET}&page=1&size=5`, {
    headers: { authorization: `Bearer ${session.accessToken}` },
  });
  expect(orders.ok()).toBeTruthy();
  const body = await orders.json();
  expect(body.data.total).toBeGreaterThan(0);
  expect(body.data.items[0].buyerId).toBeTruthy();

  for (const [path, header] of [
    ["/finance/payments/export?createdFrom=2026-01-01T00:00:00Z", "order_no"],
    ["/finance/ledger/export?createdFrom=2026-01-01T00:00:00Z", "entry_type"],
    ["/finance/payouts/export?createdFrom=2026-01-01T00:00:00Z", "payout_no"],
    ["/finance/recon/reports/export?from=2026-11-01&to=2026-11-03", "report_date"],
  ] as const) {
    const exportResponse = await request.get(`${API}${path}`, {
      headers: { authorization: `Bearer ${session.accessToken}` },
    });
    expect(exportResponse.ok(), path).toBeTruthy();
    expect(exportResponse.headers()["content-type"]).toContain("text/csv");
    expect(await exportResponse.text(), path).toContain(header);
  }

  await page.goto("/");
  await page.getByRole("menuitem", { name: "订单与仲裁" }).click();
  await page.getByPlaceholder("0x 开头的买家钱包地址").fill(BUYER_WALLET);
  await page.getByRole("button", { name: /查\s*询/ }).click();
  await expect(page.getByRole("cell", { name: /TM/ }).first()).toBeVisible();

  await page.getByRole("menuitem", { name: "财务对账" }).click();
  await expect(page.getByRole("tab", { name: "对账报告" })).toBeVisible();
  const downloadPromise = page.waitForEvent("download");
  await page.getByRole("button", { name: /导出\s*CSV/ }).first().click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toBe("recon-reports.csv");
});
