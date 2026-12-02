import { useState } from "react";

const TOKEN_KEY = "tidemall.admin.accessToken";
const ROLES_KEY = "tidemall.admin.roles";

function readRoles(): string[] {
  try {
    const raw = localStorage.getItem(ROLES_KEY);
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((role): role is string => typeof role === "string") : [];
  } catch {
    return [];
  }
}

export function saveRoles(roles: readonly string[]): void {
  localStorage.setItem(ROLES_KEY, JSON.stringify(roles));
}

export function clearRoles(): void {
  localStorage.removeItem(ROLES_KEY);
}

export type AdminPermission =
  | "order:read"
  | "aftersale:decide"
  | "finance:read"
  | "finance:payout-cancel"
  | "finance:recon-run";

const PERMISSION_ROLES: Record<AdminPermission, string[]> = {
  "order:read": ["PLATFORM_ADMIN"],
  "aftersale:decide": ["PLATFORM_ADMIN"],
  "finance:read": ["PLATFORM_ADMIN"],
  "finance:payout-cancel": ["PLATFORM_ADMIN"],
  "finance:recon-run": ["PLATFORM_ADMIN"],
};

export interface PermissionResult {
  /** 角色未知（例如仅通过 token 进入）时按后端鉴权兜底，前端不额外拦截。 */
  allowed: boolean;
  roles: string[];
  known: boolean;
}

/**
 * Button-level permission helper. The backend `@RequireRole` remains authoritative;
 * this only hides actions the current console role can never perform.
 */
export function usePermission(permission: AdminPermission): PermissionResult {
  const [roles] = useState<string[]>(() => {
    if (localStorage.getItem(TOKEN_KEY) === null) return [];
    return readRoles();
  });
  const allowed = roles.length === 0 || roles.some((role) => PERMISSION_ROLES[permission].includes(role));
  return { allowed, roles, known: roles.length > 0 };
}
