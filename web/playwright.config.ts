import { defineConfig, devices } from "@playwright/test";

const mobileUrl = process.env.E2E_MOBILE_URL ?? "http://localhost:4174";
const adminUrl = process.env.E2E_ADMIN_URL ?? "http://localhost:5174";

export default defineConfig({
  testDir: "./e2e",
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  // 平台后台与移动端测试共用同一身份服务，保持串行避免 nonce 互相覆盖。
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? "github" : "list",
  use: {
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  projects: [
    {
      name: "mobile",
      testMatch: /mobile[^/]*\.spec\.ts/,
      use: { ...devices["Pixel 7"], baseURL: mobileUrl },
    },
    {
      name: "admin",
      testMatch: /admin[^/]*\.spec\.ts/,
      use: { ...devices["Desktop Chrome"], baseURL: adminUrl },
    },
  ],
  webServer: process.env.E2E_NO_WEB_SERVER
    ? undefined
    : [
        {
          command: "pnpm --dir apps/mobile exec vite --port 4174 --strictPort",
          url: mobileUrl,
          reuseExistingServer: true,
          timeout: 60_000,
        },
        {
          command: "pnpm --dir apps/admin exec vite --port 5174 --strictPort",
          url: adminUrl,
          reuseExistingServer: true,
          timeout: 60_000,
        },
      ],
});
