import { expect, test } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_MOBILE_API ?? "http://localhost:8081/api/app/v1";
const PRODUCT = "Sonic 降噪耳机";

test("home renders CMS content and product detail", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("搜索 商品 / 店铺")).toBeVisible();
  await expect(page.getByText(PRODUCT).first()).toBeVisible();

  await page.getByText(PRODUCT).first().click();
  await expect(page.getByRole("button", { name: "加入购物车" })).toBeVisible();
  await expect(page.getByText("声谷数码")).toBeVisible();
});

test("signed-in buyer can add a product to cart", async ({ page, baseURL }) => {
  test.skip(!baseURL, "mobile base url is not configured");
  const session = await login(API, 56);
  await page.addInitScript((tokens) => {
    localStorage.setItem("tidemall.accessToken", tokens.accessToken);
    localStorage.setItem("tidemall.refreshToken", tokens.refreshToken);
    localStorage.setItem("tidemall.wallet", tokens.wallet);
  }, { accessToken: session.accessToken, refreshToken: session.refreshToken, wallet: session.user.wallet });

  await page.goto("/");
  await page.getByText(PRODUCT).first().click();
  await page.getByRole("button", { name: "加入购物车" }).click();
  await expect(page.getByText("已加入购物车")).toBeVisible();

  await page.goto("/cart");
  await expect(page.getByRole("heading", { name: "购物车" })).toBeVisible();
  await expect(page.getByText(PRODUCT).first()).toBeVisible();
});
