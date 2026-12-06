import { expect, test, type Route } from "@playwright/test";
import { login } from "./auth";

const API = process.env.E2E_MERCHANT_API ?? "http://localhost:8083/api/merchant/v1";
const ACCESS_TOKEN_KEY = "tidemall.merchant.accessToken";
// The merchant app only persists the token and re-fetches the merchant from
// /merchants/mine; mirror the resolved ID for test assertions and debugging.
const MERCHANT_ID_KEY = "tidemall.merchant.id";

interface MerchantProfile {
  id: string;
  name: string;
  status: string;
  commissionBps: number;
  payoutAddress: string;
}

interface PayoutAddressChange {
  id: string;
  merchantId: string;
  oldAddress: string;
  newAddress: string;
  changedBy: string;
  createdAt: string;
}

interface PayoutAddressChangeBody {
  newAddress: string;
  chainId: number;
  issuedAt: string;
  signature: string;
}

interface Envelope<T> {
  code: string;
  message: string | null;
  data: T;
}

interface ProductSummary {
  id: string;
  title: string;
}

interface PageData<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

interface OrderSummary {
  id: string;
  orderNo: string;
  merchantId: string;
  status: string;
  totalMinor: number;
  itemCount: number;
  paymentDeadline: string;
  createdAt: string;
}

interface OrderDetail extends OrderSummary {
  buyerId: string;
  currency: string;
  subtotalMinor: number;
  shippingMinor: number;
  discountMinor: number;
  commissionMinor: number;
  address: Record<string, unknown> | null;
  buyerNote: string | null;
  paidAt: string | null;
  items: Array<{
    id: string;
    spuId: string;
    skuId: string;
    spuTitle: string;
    skuTitle: string;
    skuAttrs: Record<string, unknown>;
    imageUrl: string | null;
    unitPriceMinor: number;
    qty: number;
    amountMinor: number;
    commissionBps: number;
    commissionMinor: number;
  }>;
}

/**
 * CI 的 seed-dev.sh 只写商品/商户，不写订单；本地或全链路环境通常已有 PAID 订单。
 * 若目标环境没有任何 PAID 订单，则用与 OpenAPI 一致的最小 fixture 覆盖订单接口，
 * 保证订单工作台的 UI 契约始终可验证，且不依赖固定订单条数或商品名。
 */
function orderFixtures(merchantId: string): { summaries: OrderSummary[]; detail: OrderDetail } {
  const createdAt = "2026-11-01T10:00:00Z";
  const deadline = "2026-11-01T10:15:00Z";
  const base = {
    merchantId,
    totalMinor: 129_900_000,
    itemCount: 2,
    paymentDeadline: deadline,
    createdAt,
  };
  const summaries: OrderSummary[] = [
    {
      ...base,
      id: "e2e-order-paid",
      orderNo: "TME2E0001",
      status: "PAID",
    },
    {
      ...base,
      id: "e2e-order-shipped",
      orderNo: "TME2E0002",
      status: "SHIPPED",
    },
  ];
  const detail: OrderDetail = {
    ...summaries[0]!,
    buyerId: "e2e-buyer",
    currency: "USDT",
    subtotalMinor: 129_900_000,
    shippingMinor: 0,
    discountMinor: 0,
    commissionMinor: 6_495_000,
    address: { receiverName: "E2E 收货人", phone: "13800000000", detail: "E2E 测试地址 1 号" },
    buyerNote: "E2E 买家备注：请尽快发货",
    paidAt: "2026-11-01T10:00:05Z",
    items: [
      {
        id: "e2e-item-1",
        spuId: "e2e-spu-1",
        skuId: "e2e-sku-1",
        spuTitle: "E2E 订单商品",
        skuTitle: "E2E 规格",
        skuAttrs: { color: "黑色" },
        imageUrl: null,
        unitPriceMinor: 64_950_000,
        qty: 2,
        amountMinor: 129_900_000,
        commissionBps: 500,
        commissionMinor: 6_495_000,
      },
    ],
  };
  return { summaries, detail };
}

test("merchant console loads seeded modules and products", async ({ page, request }) => {
  // Merchant login is signed by the Anvil default account through the BFF API,
  // so the test never needs a browser wallet extension.
  const session = await login(API, 97);
  expect(session.user.wallet.toLowerCase()).toBe("0xf39fd6e51aad88f6f4ce6ab8827279cfffb92266");

  const mineResponse = await request.get(`${API}/merchants/mine`, {
    headers: { Authorization: `Bearer ${session.accessToken}` },
  });
  expect(mineResponse.ok()).toBeTruthy();
  const mine = (await mineResponse.json()) as Envelope<MerchantProfile>;
  expect(mine.code).toBe("OK");
  expect(mine.data.name).toBe("声谷数码");
  expect(mine.data.status).toBe("ACTIVE");
  expect(mine.data.commissionBps).toBe(500);
  expect(mine.data.id).toMatch(/^[0-9a-f-]{36}$/);

  // The merchant scope header is what the console uses on every scoped call;
  // exercise it directly so a broken staff row fails before the UI does.
  const productsResponse = await request.get(`${API}/products?page=1&size=5`, {
    headers: {
      Authorization: `Bearer ${session.accessToken}`,
      "X-Merchant-Id": mine.data.id,
    },
  });
  expect(productsResponse.ok()).toBeTruthy();
  const products = (await productsResponse.json()) as Envelope<PageData<ProductSummary>>;
  expect(products.code).toBe("OK");
  // 从真实种子数据里取第一个商品定位，避免写死商品名。
  const productTitle = products.data.items[0]?.title;
  expect(productTitle).toBeTruthy();

  await page.addInitScript(
    ({ token, merchantId }) => {
      localStorage.setItem("tidemall.merchant.accessToken", token);
      localStorage.setItem("tidemall.merchant.id", merchantId);
    },
    { token: session.accessToken, merchantId: mine.data.id },
  );

  await page.goto("/");

  await expect(page.getByText("商户后台", { exact: true }).first()).toBeVisible();
  await expect(page.getByRole("menuitem", { name: "商品管理" })).toBeVisible();
  await expect(page.getByRole("menuitem", { name: "订单发货" })).toBeVisible();
  await expect(page.getByRole("menuitem", { name: "结算提现" })).toBeVisible();
  await expect(page.getByText("声谷数码", { exact: false }).first()).toBeVisible();

  const stored = await page.evaluate(
    ({ tokenKey, merchantKey }) => ({
      token: localStorage.getItem(tokenKey),
      merchantId: localStorage.getItem(merchantKey),
    }),
    { tokenKey: ACCESS_TOKEN_KEY, merchantKey: MERCHANT_ID_KEY },
  );
  expect(stored.token).toBe(session.accessToken);
  expect(stored.merchantId).toBe(mine.data.id);

  await page.getByRole("menuitem", { name: "商品管理" }).click();
  await expect(page.getByRole("cell", { name: productTitle! }).first()).toBeVisible();
});

test("merchant order workbench paginates, filters, opens detail and ship modal", async ({ page, request }) => {
  const session = await login(API, 97);
  const authHeaders = { Authorization: `Bearer ${session.accessToken}` };

  const mineResponse = await request.get(`${API}/merchants/mine`, { headers: authHeaders });
  expect(mineResponse.ok()).toBeTruthy();
  const mine = (await mineResponse.json()) as Envelope<MerchantProfile>;
  const merchantHeaders = { ...authHeaders, "X-Merchant-Id": mine.data.id };

  // 用接口返回的第一条 PAID 订单定位目标行；不假设订单总数或商品名。
  const paidResponse = await request.get(`${API}/orders?page=1&size=1&status=PAID`, {
    headers: merchantHeaders,
  });
  const paidOrders = paidResponse.ok()
    ? ((await paidResponse.json()) as Envelope<PageData<OrderSummary>>)
    : null;
  const seededOrderNo = paidOrders?.data?.items[0]?.orderNo;

  let targetOrderNo = seededOrderNo;
  if (!targetOrderNo) {
    targetOrderNo = "TME2E0001";
    const fixtures = orderFixtures(mine.data.id);
    await page.route("**/api/merchant/v1/orders**", async (route) => {
      const url = new URL(route.request().url());
      const respond = (data: unknown) =>
        route.fulfill({
          status: 200,
          contentType: "application/json",
          body: JSON.stringify({ code: "OK", message: null, data, traceId: null }),
        });
      if (url.pathname.endsWith(":ship")) {
        return respond({
          id: "e2e-shipment",
          shipmentNo: "SHIP-E2E",
          orderId: fixtures.detail.id,
          merchantId: mine.data.id,
          carrier: "E2E",
          trackingNo: "E2E-TRACK",
          status: "SHIPPED",
          shippedAt: "2026-11-01T11:00:00Z",
          deliveredAt: null,
        });
      }
      if (url.pathname.endsWith("/shipment")) return respond(null);
      const detailMatch = url.pathname.match(/\/orders\/([^/:]+)$/);
      if (detailMatch) return respond(fixtures.detail);
      const status = url.searchParams.get("status");
      const orderNo = url.searchParams.get("orderNo")?.trim().toLowerCase();
      const items = fixtures.summaries.filter(
        (item) =>
          (!status || item.status === status) &&
          (!orderNo || item.orderNo.toLowerCase().includes(orderNo)),
      );
      return respond({
        items,
        page: Number(url.searchParams.get("page") ?? "1"),
        size: Number(url.searchParams.get("size") ?? "20"),
        total: items.length,
      });
    });
  }

  // 物流详情端点用可控 fixture 返回，验证 Drawer 对承运商/运单号/状态/时间的渲染。
  const shipmentFixture = {
    id: "e2e-shipment-detail",
    shipmentNo: "SHIP-DETAIL-E2E",
    orderId: "e2e-order-paid",
    merchantId: mine.data.id,
    carrier: "顺丰",
    trackingNo: "SF-E2E-001",
    status: "SHIPPED",
    shippedAt: "2026-11-01T11:00:00Z",
    deliveredAt: null,
  };
  await page.route(`**/api/merchant/v1/orders/${targetOrderNo}/shipment`, (route) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({
        code: "OK",
        message: null,
        data: shipmentFixture,
        traceId: null,
      }),
    }),
  );

  await page.addInitScript(
    ({ token, merchantId }) => {
      localStorage.setItem("tidemall.merchant.accessToken", token);
      localStorage.setItem("tidemall.merchant.id", merchantId);
    },
    { token: session.accessToken, merchantId: mine.data.id },
  );

  const orderRequests: string[] = [];
  const shipmentRequests: string[] = [];
  page.on("request", (req) => {
    if (req.url().includes("/api/merchant/v1/orders")) orderRequests.push(req.url());
    if (req.url().includes("/shipment")) shipmentRequests.push(req.url());
  });

  await page.goto("/");
  await page.getByRole("menuitem", { name: "订单发货" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "订单发货" })).toBeVisible();

  // 列表必须走服务端分页（默认 page=1&size=20），而不是一次性拉取 50 条后前端分页。
  await expect
    .poll(() => orderRequests.some((url) => /[?&]page=1(&|$)/.test(url) && /[?&]size=20(&|$)/.test(url)), {
      message: "order list should request the server with page=1&size=20",
    })
    .toBe(true);
  expect(orderRequests.some((url) => /[?&]size=50(&|$)/.test(url))).toBe(false);

  // 状态筛选通过 status 参数交给服务端，而不是本地过滤。
  const requestsBeforeFilter = orderRequests.length;
  await page.getByTitle("全部状态").click();
  await page.getByTitle("待发货（PAID）").click();
  await expect
    .poll(() => orderRequests.slice(requestsBeforeFilter).some((url) => url.includes("status=PAID")), {
      message: "status filter should be sent to the server",
    })
    .toBe(true);

  const targetRow = page.getByRole("row", { name: new RegExp(targetOrderNo) });
  await expect(targetRow).toBeVisible();
  await expect(targetRow).toContainText("PAID");

  // 订单号搜索交给服务端：请求必须带 orderNo，且页码重置为 1。
  const orderSearchSuffix = targetOrderNo.slice(-6);
  const requestsBeforeSearch = orderRequests.length;
  const orderSearch = page.getByLabel("订单号搜索");
  await orderSearch.fill(orderSearchSuffix);
  await orderSearch.press("Enter");
  await expect
    .poll(
      () =>
        orderRequests
          .slice(requestsBeforeSearch)
          .some((url) => url.includes(`orderNo=${orderSearchSuffix}`) && /[?&]page=1(&|$)/.test(url)),
      { message: "orderNo search should be sent to the server with page reset to 1" },
    )
    .toBe(true);
  await expect(page.getByText(/服务端搜索订单号/)).toBeVisible();
  await expect(targetRow).toBeVisible();

  await orderSearch.fill("");
  await orderSearch.press("Enter");
  await expect(targetRow).toBeVisible();

  await targetRow.getByRole("button", { name: targetOrderNo }).click();
  const drawer = page.getByRole("dialog", { name: /订单详情/ });
  await expect(drawer).toBeVisible();
  await expect(drawer.getByText("收货信息", { exact: true })).toBeVisible();
  await expect(drawer.getByText("商品清单", { exact: true })).toBeVisible();
  await expect(drawer.getByText("买家备注", { exact: true })).toBeVisible();
  await expect(drawer.getByText("支付截止", { exact: true })).toBeVisible();

  // 详情必须调用 shipment 端点并展示物流字段。
  await expect
    .poll(
      () => shipmentRequests.some((url) => url.includes(`/orders/${targetOrderNo}/shipment`)),
      { message: "detail drawer should request the shipment endpoint" },
    )
    .toBe(true);
  await expect(drawer.getByText("承运商", { exact: true })).toBeVisible();
  await expect(drawer.getByText("顺丰", { exact: true })).toBeVisible();
  await expect(drawer.getByText("SF-E2E-001", { exact: true })).toBeVisible();
  await expect(drawer.getByText("发货时间", { exact: true })).toBeVisible();
  await expect(drawer.getByText("签收时间", { exact: true })).toBeVisible();
  await expect(drawer.getByText("未签收", { exact: true })).toBeVisible();

  await drawer.getByRole("button", { name: /^发\s*货$/ }).click();
  const shipModal = page.getByRole("dialog", { name: /^发货 · / });
  await expect(shipModal).toBeVisible();
  await expect(shipModal.getByText("收货地址", { exact: true })).toBeVisible();
  await expect(shipModal.getByText("商品", { exact: true })).toBeVisible();
  await expect(shipModal.getByText("买家备注", { exact: true })).toBeVisible();
  await expect(shipModal.getByLabel("物流公司")).toBeVisible();
  await expect(shipModal.getByLabel("物流单号")).toBeVisible();
  await expect(shipModal.getByRole("button", { name: "确认发货" })).toBeVisible();

  // 不提交真实发货，避免破坏种子订单；关闭后回到详情。
  await shipModal.getByRole("button", { name: /^取\s*消$/ }).click();
  await expect(shipModal).toBeHidden();
  await drawer.locator(".ant-drawer-close").click();
  await expect(drawer).toBeHidden();
});

test("merchant rotates payout address with an owner signature", async ({ page, request }) => {
  const session = await login(API, 97);
  const authHeaders = { Authorization: `Bearer ${session.accessToken}` };
  const mineResponse = await request.get(`${API}/merchants/mine`, { headers: authHeaders });
  expect(mineResponse.ok()).toBeTruthy();
  const mine = (await mineResponse.json()) as Envelope<MerchantProfile>;
  const currentPayout = mine.data.payoutAddress.toLowerCase();

  // 不修改真实种子数据：GET mine / PUT payout-address / 变更历史全部走可控 mock。
  let currentMerchant = mine.data;
  let payoutPutBody: PayoutAddressChangeBody | null = null;
  let historyItems: PayoutAddressChange[] = [];
  const fulfill = (route: Route, data: unknown) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({ code: "OK", message: null, data, traceId: null }),
    });

  await page.route("**/api/merchant/v1/merchants/mine", async (route) => {
    if (route.request().method() !== "GET") return route.fallback();
    await fulfill(route, currentMerchant);
  });
  await page.route("**/api/merchant/v1/merchants/mine/payout-address-changes**", async (route) => {
    await fulfill(route, {
      items: historyItems,
      page: 1,
      size: 10,
      total: historyItems.length,
    });
  });
  await page.route("**/api/merchant/v1/merchants/mine/payout-address", async (route) => {
    if (route.request().method() !== "PUT") return route.fallback();
    const body = route.request().postDataJSON() as PayoutAddressChangeBody;
    payoutPutBody = body;
    historyItems = [
      {
        id: "e2e-payout-change",
        merchantId: mine.data.id,
        oldAddress: currentPayout,
        newAddress: body.newAddress,
        changedBy: "e2e",
        createdAt: new Date().toISOString(),
      },
    ];
    currentMerchant = { ...mine.data, payoutAddress: body.newAddress };
    await fulfill(route, currentMerchant);
  });

  // 注入最小 EIP-1193 provider：签名只记录消息并返回固定签名，不触达真实链/后端。
  await page.addInitScript(
    ({ account }) => {
      const listeners = new Map<string, Array<(...args: unknown[]) => void>>();
      const provider = {
        isMetaMask: true,
        async request({ method, params }: { method: string; params?: unknown[] }) {
          if (method === "eth_requestAccounts" || method === "eth_accounts") return [account];
          if (method === "eth_chainId") return "0x61";
          if (method === "net_version") return "97";
          if (method === "personal_sign") {
            const payload = params?.[0];
            let message = typeof payload === "string" ? payload : "";
            if (message.startsWith("0x")) {
              const bytes = new Uint8Array((message.length - 2) / 2);
              for (let i = 0; i < bytes.length; i += 1) {
                bytes[i] = Number.parseInt(message.slice(2 + i * 2, 4 + i * 2), 16);
              }
              message = new TextDecoder().decode(bytes);
            }
            const store = window as unknown as { __signedMessages?: string[] };
            store.__signedMessages = [...(store.__signedMessages ?? []), message];
            return `0x${"11".repeat(65)}`;
          }
          return null;
        },
        on(event: string, handler: (...args: unknown[]) => void) {
          listeners.set(event, [...(listeners.get(event) ?? []), handler]);
        },
        removeListener(event: string, handler: (...args: unknown[]) => void) {
          listeners.set(event, (listeners.get(event) ?? []).filter((item) => item !== handler));
        },
      };
      Object.defineProperty(window, "ethereum", { value: provider, configurable: true });
    },
    { account: session.user.wallet },
  );

  await page.addInitScript(
    ({ token, merchantId }) => {
      localStorage.setItem("tidemall.merchant.accessToken", token);
      localStorage.setItem("tidemall.merchant.id", merchantId);
    },
    { token: session.accessToken, merchantId: mine.data.id },
  );

  await page.goto("/");
  await page.getByRole("menuitem", { name: "店铺设置" }).click();
  await expect(page.locator(".ant-card-head-title", { hasText: "店铺设置" })).toBeVisible();
  await expect(page.getByText(currentPayout, { exact: true }).first()).toBeVisible();

  await page.getByRole("button", { name: "更换收款地址" }).click();
  const dialog = page.getByRole("dialog", { name: "更换收款地址" });
  await expect(dialog).toBeVisible();

  const newAddress = `0x${"a1".repeat(20)}`;
  const typedAddress = `0x${"A1".repeat(20)}`;
  const addressInput = dialog.getByLabel("新收款地址");
  await addressInput.fill(typedAddress);
  // 前端强制小写后再校验/签名/提交。
  await expect(addressInput).toHaveValue(newAddress);

  await dialog.getByRole("button", { name: "签名并提交" }).click();
  await expect
    .poll(() => payoutPutBody, { message: "payout address PUT should be issued" })
    .not.toBeNull();
  const body = payoutPutBody as unknown as PayoutAddressChangeBody;
  expect(body.newAddress).toBe(newAddress);
  expect(body.chainId).toBe(97);
  expect(body.issuedAt).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z$/);
  expect(body.signature).toBe(`0x${"11".repeat(65)}`);

  const signedMessages = await page.evaluate(
    () => (window as unknown as { __signedMessages?: string[] }).__signedMessages ?? [],
  );
  const expectedMessage = [
    "Payout address change",
    "domain: tidemall.merchant.payout-address",
    `chainId: ${body.chainId}`,
    `merchantId: ${mine.data.id}`,
    `oldAddress: ${currentPayout}`,
    `newAddress: ${newAddress}`,
    `issuedAt: ${body.issuedAt}`,
  ].join("\n");
  expect(signedMessages).toContain(expectedMessage);

  await expect(dialog).toBeHidden();
  await expect(page.getByText(newAddress, { exact: true }).first()).toBeVisible();
  await expect(page.locator(".ant-table-row", { hasText: newAddress })).toBeVisible();
});

test("merchant session refreshes an expired access token", async ({ page }) => {
  const session = await login(API, 97);
  await page.addInitScript((stored) => {
    localStorage.setItem("tidemall.merchant.accessToken", "expired-access-token");
    localStorage.setItem("tidemall.merchant.refreshToken", stored.refreshToken);
    localStorage.setItem("tidemall.merchant.sessionExpiresAt", String(Date.now() - 1000));
  }, { refreshToken: session.refreshToken });

  await page.goto("/");
  await expect(page.getByText("商户信息", { exact: true })).toBeVisible();
  const token = await page.evaluate(() => localStorage.getItem("tidemall.merchant.accessToken"));
  expect(token).not.toBe("expired-access-token");
});
