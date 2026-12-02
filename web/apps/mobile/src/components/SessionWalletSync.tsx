import { useCallback } from "react";
import { useAccountEffect } from "wagmi";
import { getRefreshToken } from "../lib/session";
import { useSignOut } from "./useSignOut";

/**
 * Keeps the local session in sync with the wallet. If the wallet disconnects
 * from its own UI (extension locked, account removed, "disconnect" in the
 * wallet app) the buyer session must not survive.
 *
 * Rendered once at the app root, inside <WagmiProvider> + <QueryClientProvider>.
 */
export function SessionWalletSync() {
  const { signOut } = useSignOut();

  const handleDisconnect = useCallback(() => {
    // An explicit logout clears storage *before* disconnecting the wallet, so a
    // missing refresh token means there is nothing left to clean up here.
    if (!getRefreshToken()) return;
    void signOut({ disconnectWallet: false });
  }, [signOut]);

  useAccountEffect({ onDisconnect: handleDisconnect });

  return null;
}
