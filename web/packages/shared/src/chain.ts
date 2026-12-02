import { bsc, bscTestnet } from "viem/chains";

export const SUPPORTED_CHAIN_IDS = [bsc.id, bscTestnet.id] as const;
export type SupportedChainId = (typeof SUPPORTED_CHAIN_IDS)[number];

/** BSC mainnet USDT (BEP-20, 18 decimals). */
export const BSC_USDT: `0x${string}` = "0x55d398326f99059fF775485246999027B3197955";
export const ZERO_ADDRESS = "0x0000000000000000000000000000000000000000" as const;

export interface ChainConfig {
  chainId: SupportedChainId;
  usdt: `0x${string}`;
  router: `0x${string}`;
}

const DEFAULTS: Record<SupportedChainId, ChainConfig> = {
  [bsc.id]: { chainId: bsc.id, usdt: BSC_USDT, router: ZERO_ADDRESS },
  [bscTestnet.id]: { chainId: bscTestnet.id, usdt: ZERO_ADDRESS, router: ZERO_ADDRESS },
};

/** Resolves chain addresses, letting the app override testnet values from its env. */
export function resolveChainConfig(
  chainId: number,
  overrides: Partial<Pick<ChainConfig, "usdt" | "router">> = {},
): ChainConfig {
  const base = isSupportedChain(chainId) ? DEFAULTS[chainId] : DEFAULTS[bscTestnet.id];
  return { ...base, ...overrides };
}

export const ERC20_ABI = [
  { type: "function", name: "balanceOf", stateMutability: "view", inputs: [{ name: "account", type: "address" }], outputs: [{ type: "uint256" }] },
  { type: "function", name: "allowance", stateMutability: "view", inputs: [{ name: "owner", type: "address" }, { name: "spender", type: "address" }], outputs: [{ type: "uint256" }] },
  { type: "function", name: "approve", stateMutability: "nonpayable", inputs: [{ name: "spender", type: "address" }, { name: "amount", type: "uint256" }], outputs: [{ type: "bool" }] },
] as const;

export const PAYMENT_ROUTER_ABI = [
  {
    type: "function",
    name: "withdraw",
    stateMutability: "nonpayable",
    inputs: [{ name: "to", type: "address" }],
    outputs: [],
  },
  {
    type: "function",
    name: "payOrder",
    stateMutability: "nonpayable",
    inputs: [
      { name: "orderKey", type: "bytes32" },
      { name: "merchant", type: "address" },
      { name: "amount", type: "uint256" },
      { name: "deadline", type: "uint256" },
    ],
    outputs: [],
  },
  {
    type: "function",
    name: "setMerchantFeeBps",
    stateMutability: "nonpayable",
    inputs: [
      { name: "merchant", type: "address" },
      { name: "newFeeBps", type: "uint16" },
    ],
    outputs: [],
  },
  {
    type: "function",
    name: "merchantFeeBpsOf",
    stateMutability: "view",
    inputs: [{ name: "merchant", type: "address" }],
    outputs: [{ name: "", type: "uint16" }],
  },
  {
    type: "event",
    name: "OrderPaid",
    inputs: [
      { name: "orderKey", type: "bytes32", indexed: true },
      { name: "payer", type: "address", indexed: true },
      { name: "merchant", type: "address", indexed: true },
      { name: "amount", type: "uint256", indexed: false },
      { name: "fee", type: "uint256", indexed: false },
    ],
  },
] as const;

export function isSupportedChain(chainId?: number): chainId is SupportedChainId {
  return chainId === bsc.id || chainId === bscTestnet.id;
}
