import { createConfig, http } from "wagmi";
import { bsc, bscTestnet } from "wagmi/chains";
import { injected } from "wagmi/connectors";

export const wagmiConfig = createConfig({
  chains: [bsc, bscTestnet],
  connectors: [injected()],
  transports: {
    [bsc.id]: http(import.meta.env.VITE_BSC_RPC_URL ?? "https://bsc-dataseed.binance.org"),
    [bscTestnet.id]: http(import.meta.env.VITE_BSC_TESTNET_RPC_URL ?? "https://data-seed-prebsc-1-s1.binance.org:8545"),
  },
});
