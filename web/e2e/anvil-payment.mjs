import { privateKeyToAccount } from "viem/accounts";
import { createPublicClient, createWalletClient, http } from "viem";

const API = process.env.ANVIL_API_URL ?? "http://localhost:18081/api/app/v1";
const RPC = process.env.ANVIL_RPC_URL ?? "http://127.0.0.1:8545";
const USDT = process.env.ANVIL_USDT_ADDRESS;
const ROUTER = process.env.ANVIL_ROUTER_ADDRESS;
const KEY = process.env.ANVIL_PRIVATE_KEY ?? "0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80";

if (!USDT || !ROUTER) throw new Error("ANVIL_USDT_ADDRESS and ANVIL_ROUTER_ADDRESS are required");

const account = privateKeyToAccount(KEY);
const publicClient = createPublicClient({ transport: http(RPC) });
const wallet = createWalletClient({ account, transport: http(RPC) });

const erc20 = [
  {
    type: "function", name: "mint", stateMutability: "nonpayable",
    inputs: [{ name: "to", type: "address" }, { name: "amount", type: "uint256" }], outputs: [],
  },
  {
    type: "function", name: "approve", stateMutability: "nonpayable",
    inputs: [{ name: "spender", type: "address" }, { name: "amount", type: "uint256" }], outputs: [{ type: "bool" }],
  },
];
const router = [
  {
    type: "function", name: "payOrder", stateMutability: "nonpayable",
    inputs: [
      { name: "orderKey", type: "bytes32" },
      { name: "merchant", type: "address" },
      { name: "amount", type: "uint256" },
      { name: "deadline", type: "uint256" },
    ],
    outputs: [],
  },
];

async function call(path, init = {}) {
  const response = await fetch(`${API}${path}`, {
    ...init,
    headers: { "content-type": "application/json", ...(init.headers ?? {}) },
  });
  const body = await response.json();
  if (!response.ok || body.code !== "OK") {
    throw new Error(`${path} -> ${body.code} ${body.message ?? ""}`);
  }
  return body.data;
}

async function main() {
  const nonce = await call("/auth/nonce", {
    method: "POST", body: JSON.stringify({ address: account.address, chainId: 56 }),
  });
  const signature = await account.signMessage({ message: nonce.message });
  const session = await call("/auth/verify", {
    method: "POST",
    body: JSON.stringify({
      address: account.address, chainId: 56, signature, nonce: nonce.nonce, deviceId: "anvil-e2e",
    }),
  });
  const auth = { authorization: `Bearer ${session.accessToken}` };

  const home = await call("/home");
  let skuId = home.flashSales?.[0]?.items?.[0]?.skuId;
  if (!skuId) {
    const spu = home.recommended?.[0];
    if (!spu) throw new Error("no sellable product found");
    const detail = await call(`/products/${spu.id}`);
    skuId = detail.skus?.[0]?.id;
  }
  if (!skuId) throw new Error("no SKU found for the selected product");

  const cart = await call("/cart", {
    method: "POST", headers: auth, body: JSON.stringify({ skuId, qty: 1 }),
  });
  const item = cart.items?.find((line) => line.skuId === skuId) ?? cart.items?.[0];
  if (!item) throw new Error("cart did not contain the added item");
  await call(`/cart/items/${item.id}/selected`, {
    method: "PUT", headers: auth, body: JSON.stringify({ selected: true }),
  });

  const order = await call("/orders", {
    method: "POST",
    headers: { ...auth, "Idempotency-Key": crypto.randomUUID() },
    body: JSON.stringify({
      items: [{ skuId, qty: 1 }],
      address: { receiverName: "Anvil E2E", phone: "13800000000", detail: "local chain" },
    }),
  });
  const intent = await call(`/orders/${order.orderNo}/payment-intent`, {
    method: "POST", headers: auth,
  });

  const amount = BigInt(intent.chainAmount);
  const deadline = BigInt(Math.floor(new Date(intent.expiresAt).getTime() / 1000));
  for (const [address, abi, functionName, args] of [
    [USDT, erc20, "mint", [account.address, amount * 2n]],
    [USDT, erc20, "approve", [ROUTER, amount]],
    [ROUTER, router, "payOrder", [intent.orderKey, intent.merchantAddress, amount, deadline]],
  ]) {
    const hash = await wallet.writeContract({ address, abi, functionName, args });
    const receipt = await publicClient.waitForTransactionReceipt({ hash });
    if (receipt.status !== "success") throw new Error(`${functionName} reverted: ${hash}`);
  }

  const deadlineAt = Date.now() + 90_000;
  let payment = intent;
  while (Date.now() < deadlineAt) {
    payment = await call(`/orders/${order.orderNo}/payment`, { headers: auth });
    if (payment.status === "CONFIRMED") break;
    await new Promise((resolve) => setTimeout(resolve, 1500));
  }
  if (payment.status !== "CONFIRMED") {
    throw new Error(`payment not confirmed, last status=${payment.status}`);
  }
  const paidOrder = await call(`/orders/${order.orderNo}`, { headers: auth });
  if (paidOrder.status !== "PAID") {
    throw new Error(`order status is ${paidOrder.status}, expected PAID`);
  }
  console.log(JSON.stringify({
    orderNo: order.orderNo,
    orderKey: payment.orderKey,
    status: payment.status,
    orderStatus: paidOrder.status,
    txHash: payment.txHash,
    confirmations: payment.confirmations,
  }, null, 2));
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
