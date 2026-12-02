import { useCallback, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useDisconnect } from "wagmi";
import { performSignOut, type SignOutResult } from "./signOut";

export interface SignOutOptions {
  /** Disconnect the wagmi account as part of signing out (default: true). */
  disconnectWallet?: boolean;
}

/**
 * Unified buyer sign-out: revoke the refresh token, wipe every local
 * credential, drop cached queries and disconnect the wallet.
 */
export function useSignOut(): {
  signOut: (options?: SignOutOptions) => Promise<SignOutResult>;
  pending: boolean;
} {
  const { disconnectAsync } = useDisconnect();
  const queryClient = useQueryClient();
  const [pending, setPending] = useState(false);

  const signOut = useCallback(
    async (options?: SignOutOptions): Promise<SignOutResult> => {
      setPending(true);
      try {
        return await performSignOut({
          disconnectWallet: options?.disconnectWallet === false ? undefined : disconnectAsync,
          clearCache: () => queryClient.clear(),
        });
      } finally {
        setPending(false);
      }
    },
    [disconnectAsync, queryClient],
  );

  return { signOut, pending };
}
