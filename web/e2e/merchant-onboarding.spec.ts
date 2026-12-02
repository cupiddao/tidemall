import { expect, test } from "@playwright/test";
import { generatePrivateKey } from "viem/accounts";
import { login } from "./auth";

const MOBILE_API = process.env.E2E_MOBILE_API ?? "http://localhost:8081/api/app/v1";
const ADMIN_API = process.env.E2E_ADMIN_API ?? "http://localhost:8082/api/admin/v1";
const MERCHANT_API = process.env.E2E_MERCHANT_API ?? "http://localhost:8083/api/merchant/v1";
const MERCHANT_URL = process.env.E2E_MERCHANT_URL ?? "http://localhost:5175";

interface MerchantRow {
  id: string;
  name: string;
  status: string;
}

test("buyer applies, platform approves, merchant console unlocks", async ({ page, browser }) => {
  const applicantKey = generatePrivateKey();
  const suffix = Date.now().toString(36).slice(-6);
  const name = `E2E 商户 ${suffix}`;
  const slug = `e2e-shop-${suffix}`;

  const applicant = await login(MOBILE_API, 56, applicantKey);
  await page.addInitScript(
    (session) => {
      localStorage.setItem("tidemall.accessToken", session.accessToken);
      localStorage.setItem("tidemall.refreshToken", session.refreshToken);
      localStorage.setItem("tidemall.wallet", session.wallet);
    },
    { accessToken: applicant.accessToken, refreshToken: applicant.refreshToken, wallet: applicant.user.wallet },
  );

  await page.goto("/merchant-apply");
  await expect(page.getByRole("heading", { name: "申请成为商户" })).toBeVisible();
  await page.getByPlaceholder("例如：声谷数码").fill(name);
  await page.getByPlaceholder("shenggu-digital").fill(slug);
  await page.getByLabel("联系人").fill("E2E 测试");
  await page.getByLabel("联系电话").fill("13800000000");
  await page.getByRole("button", { name: "提交入驻申请" }).click();
  await expect(page.getByText("审核中")).toBeVisible();

  const admin = await login(ADMIN_API, 97);
  const pendingResponse = await fetch(`${ADMIN_API}/merchants?status=PENDING&page=1&size=100`, {
    headers: { authorization: `Bearer ${admin.accessToken}` },
  });
  const pendingBody = (await pendingResponse.json()) as { data: { items: MerchantRow[] } };
  const application = pendingBody.data.items.find((item) => item.name === name);
  expect(application, "new application should appear in the admin pending list").toBeTruthy();

  const approveResponse = await fetch(`${ADMIN_API}/merchants/${application!.id}:approve`, {
    method: "POST",
    headers: { authorization: `Bearer ${admin.accessToken}` },
  });
  expect(approveResponse.ok).toBeTruthy();

  await page.reload();
  await expect(page.getByText("已通过")).toBeVisible();
  await expect(page.getByRole("link", { name: "进入商户后台" })).toBeVisible();

  const merchantSession = await login(MERCHANT_API, 97, applicantKey);
  const merchantContext = await browser.newContext();
  const merchantPage = await merchantContext.newPage();
  await merchantPage.addInitScript((token) => {
    localStorage.setItem("tidemall.merchant.accessToken", token);
  }, merchantSession.accessToken);
  await merchantPage.goto(MERCHANT_URL);
  await expect(merchantPage.getByText("潮汐集市 · 商户")).toBeVisible();
  await expect(merchantPage.getByText(name, { exact: true })).toBeVisible();
  await expect(merchantPage.getByText("商户信息")).toBeVisible();
  await merchantContext.close();
});

test("rejected applicant sees the review note and can resubmit", async ({ page }) => {
  const applicantKey = generatePrivateKey();
  const suffix = Date.now().toString(36).slice(-6);
  const name = `E2E 驳回 ${suffix}`;
  const slug = `e2e-reject-${suffix}`;

  const applicant = await login(MOBILE_API, 56, applicantKey);
  await page.addInitScript(
    (session) => {
      localStorage.setItem("tidemall.accessToken", session.accessToken);
      localStorage.setItem("tidemall.refreshToken", session.refreshToken);
      localStorage.setItem("tidemall.wallet", session.wallet);
    },
    { accessToken: applicant.accessToken, refreshToken: applicant.refreshToken, wallet: applicant.user.wallet },
  );

  await page.goto("/merchant-apply");
  await page.getByPlaceholder("例如：声谷数码").fill(name);
  await page.getByPlaceholder("shenggu-digital").fill(slug);
  await page.getByRole("button", { name: "提交入驻申请" }).click();
  await expect(page.getByText("审核中")).toBeVisible();

  const admin = await login(ADMIN_API, 97);
  const pendingResponse = await fetch(`${ADMIN_API}/merchants?status=PENDING&page=1&size=100`, {
    headers: { authorization: `Bearer ${admin.accessToken}` },
  });
  const pendingBody = (await pendingResponse.json()) as { data: { items: MerchantRow[] } };
  const application = pendingBody.data.items.find((item) => item.name === name);
  expect(application, "new application should appear in the admin pending list").toBeTruthy();

  const rejectResponse = await fetch(`${ADMIN_API}/merchants/${application!.id}:reject`, {
    method: "POST",
    headers: { authorization: `Bearer ${admin.accessToken}`, "content-type": "application/json" },
    body: JSON.stringify({ reason: "请补充营业执照信息" }),
  });
  expect(rejectResponse.ok).toBeTruthy();

  await page.reload();
  await expect(page.getByText("未通过")).toBeVisible();
  await expect(page.getByText("请补充营业执照信息", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "修改资料并重新提交" }).click();
  await expect(page.getByRole("heading", { name: "重新提交资料" })).toBeVisible();
  await page.getByPlaceholder("例如：声谷数码").fill(`${name} 已补充`);
  await page.getByRole("button", { name: "提交入驻申请" }).click();
  await expect(page.getByText("审核中")).toBeVisible();
});
