import { logout } from "../lib/api";
import { clearStoredSession, getRefreshToken } from "../lib/session";

export interface SignOutResult {
  /** `true` only when the server confirmed /auth/logout. */
  remoteRevoked: boolean;
}

export interface SignOutDependencies {
  /** Disconnects the wagmi account; may reject without affecting local cleanup. */
  disconnectWallet?: () => Promise<unknown>;
  /** Clears in-memory caches (TanStack Query) after the local session is gone. */
  clearCache?: () => void;
}

const REVOKE_TIMEOUT_MS = 6_000;
const DISCONNECT_TIMEOUT_MS = 4_000;

function delay(timeoutMs: number): { promise: Promise<void>; cancel: () => void } {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const promise = new Promise<void>((resolve) => {
    timer = setTimeout(resolve, timeoutMs);
  });
  return {
    promise,
    cancel: () => {
      if (timer !== undefined) clearTimeout(timer);
    },
  };
}

/** Resolves once `task` settles or the timeout elapses, never rejects. */
function settleWithin(task: Promise<unknown>, timeoutMs: number): Promise<void> {
  const timeout = delay(timeoutMs);
  return Promise.race([task.then(() => undefined, () => undefined), timeout.promise]).finally(
    timeout.cancel,
  );
}

/**
 * Best-effort server-side revoke. Never throws and never logs the token: the
 * caller has already decided that local credentials must be dropped either way.
 */
export function revokeRefreshToken(refreshToken: string): Promise<boolean> {
  const request = logout(refreshToken).then(
    () => true,
    () => false,
  );
  const timeout = delay(REVOKE_TIMEOUT_MS);
  const timedOut = timeout.promise.then(() => false);
  return Promise.race([request, timedOut]).finally(timeout.cancel);
}

/**
 * Pure sign-out sequence shared by the settings page, the wallet button and the
 * wallet-disconnect watcher.
 *
 * Order matters: the revoke request is started *before* storage is cleared so
 * the api client can still read the access token synchronously, then every
 * local credential is removed unconditionally.
 */
export async function performSignOut(dependencies: SignOutDependencies = {}): Promise<SignOutResult> {
  const refreshToken = getRefreshToken();
  const revoke = refreshToken ? revokeRefreshToken(refreshToken) : Promise.resolve(false);

  clearStoredSession();
  dependencies.clearCache?.();

  const disconnect = dependencies.disconnectWallet
    ? settleWithin(dependencies.disconnectWallet(), DISCONNECT_TIMEOUT_MS)
    : Promise.resolve();
  const [remoteRevoked] = await Promise.all([revoke, disconnect]);

  return { remoteRevoked };
}
