import { defineConfig, devices } from "@playwright/test";

const mobileUrl = process.env.E2E_MOBILE_URL ?? "http://localhost:4174";
const adminUrl = process.env.E2E_ADMIN_URL ?? "http://localhost:5174";
const merchantUrl = process.env.E2E_MERCHANT_URL ?? "http://localhost:5175";

export default defineConfig({
  testDir: "./e2e",
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  // Admin and merchant sign in with the same Anvil wallet on chainId 97, and the
  // identity nonce key is scoped by (chainId, wallet). Keep projects serial so the
  // two logins cannot overwrite each other's nonce.
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? "github" : "list",
  use: {
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  projects: [
    // testMatch is a path regex, so allow sibling spec files (admin-*.spec.ts,
    // mobile-*.spec.ts) while keeping merchant on the single filename.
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
    {
      name: "merchant",
      testMatch: /merchant\.spec\.ts/,
      use: { ...devices["Desktop Chrome"], baseURL: merchantUrl },
    },
    {
      name: "onboarding",
      testMatch: /merchant-onboarding\.spec\.ts/,
      use: { ...devices["Desktop Chrome"], baseURL: mobileUrl },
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
        {
          command: "pnpm --dir apps/merchant exec vite --port 5175 --strictPort",
          url: merchantUrl,
          reuseExistingServer: true,
          timeout: 60_000,
        },
      ],
});
