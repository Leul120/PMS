"use client";

import { create } from "zustand";
import { persist, createJSONStorage } from "zustand/middleware";
import type { OperatingContext, OrganizationType } from "@/lib/operating-context";

/** Role names are tenant-defined strings (no fixed union). */
export type UserRole = string;

export type RoleFamily = "BUYER" | "VENDOR" | "PLATFORM";

/** Humanize ROLE_NAME → "Role Name". */
export function formatRoleLabel(role: string | undefined | null): string {
  if (!role) return "";
  return role
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

/**
 * Vendor-family roles: explicit session roleFamily, else name starts with VENDOR.
 */
export function isVendorRole(
  role: string | undefined | null,
  roleFamily?: string | null
): boolean {
  if (roleFamily) {
    return roleFamily.toUpperCase() === "VENDOR";
  }
  if (!role) return false;
  const r = role.toUpperCase();
  return r === "VENDOR" || r.startsWith("VENDOR_");
}

export function isBuyerRole(
  role: string | undefined | null,
  roleFamily?: string | null
): boolean {
  if (roleFamily) {
    const f = roleFamily.toUpperCase();
    return f === "BUYER" || f === "PLATFORM";
  }
  if (!role) return false;
  const r = role.toUpperCase();
  if (r === "SUPER_ADMIN") return true;
  return !isVendorRole(r);
}

export interface TenantInfo {
  tenantId: number;
  tenantName: string;
  tenantDomain: string;
}

export interface User {
  id: string;
  userId: string;
  email: string;
  firstName: string;
  lastName: string;
  fullName?: string;
  role: UserRole;
  roleName?: UserRole;
  active: boolean;
  tenantId?: number;
  tenantName?: string;
  tenantDomain?: string;
  /** Primary procurement role (unchanged when switching to Sales context). */
  procurementRole?: UserRole;
}

interface AuthState {
  user: User | null;
  token: string | null;
  /** Effective permission keys for the current authenticated session (from JWT/login). */
  permissions: string[] | null;
  tenantId: number | null;
  tenantName: string | null;
  tenantDomain: string | null;
  organizationType: OrganizationType | null;
  operatingContext: OperatingContext;
  availableContexts: string[];
  supplierRoleName: string | null;
  roleFamily: RoleFamily | null;
  isAuthenticated: boolean;
  setAuth: (
    user: User,
    token: string,
    tenant?: TenantInfo,
    session?: {
      organizationType?: OrganizationType;
      operatingContext?: OperatingContext;
      availableContexts?: string[];
      supplierRole?: string | null;
      permissions?: string[];
      roleFamily?: RoleFamily | string | null;
    },
  ) => void;
  logout: () => void;
  hasRole: (roles: string[]) => boolean;
  hasPermission: (permission: string) => boolean;
  hasAnyPermission: (permissions: string[]) => boolean;
  isSalesContext: () => boolean;
}

/** Permission keys are free-form strings matching the auth catalog. */
export type Permission = string;

function isValidJwt(token: string): boolean {
  const parts = token.split(".");
  return parts.length === 3 && parts.every((p) => p.length > 0);
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set, get) => ({
      user: null,
      token: null,
      permissions: null,
      tenantId: null,
      tenantName: null,
      tenantDomain: null,
      organizationType: null,
      operatingContext: "PROCUREMENT",
      availableContexts: [],
      supplierRoleName: null,
      roleFamily: null,
      isAuthenticated: false,
      setAuth: (user, token, tenant?, session?) =>
        set({
          user,
          token,
          permissions: session?.permissions ?? get().permissions ?? null,
          tenantId: tenant?.tenantId ?? user.tenantId ?? null,
          tenantName: tenant?.tenantName ?? user.tenantName ?? null,
          tenantDomain: tenant?.tenantDomain ?? user.tenantDomain ?? null,
          organizationType: session?.organizationType ?? null,
          operatingContext: session?.operatingContext ?? "PROCUREMENT",
          availableContexts: session?.availableContexts ?? [],
          supplierRoleName: session?.supplierRole ?? null,
          roleFamily: (session?.roleFamily as RoleFamily) ?? get().roleFamily ?? null,
          isAuthenticated: true,
        }),
      logout: () =>
        set({
          user: null,
          token: null,
          permissions: null,
          tenantId: null,
          tenantName: null,
          tenantDomain: null,
          organizationType: null,
          operatingContext: "PROCUREMENT",
          availableContexts: [],
          supplierRoleName: null,
          roleFamily: null,
          isAuthenticated: false,
        }),
      isSalesContext: () => get().operatingContext === "SALES",
      hasRole: (roles) => {
        const { user } = get();
        if (!user) return false;
        const userRole = (user.role || user.roleName || "").toUpperCase();
        return !!userRole && roles.map((r) => r.toUpperCase()).includes(userRole);
      },
      hasPermission: (permission) => {
        const { user, permissions } = get();
        if (!user) return false;
        const userRole = (user.role || user.roleName || "").toUpperCase();
        // Platform super-admin always allowed
        if (userRole === "SUPER_ADMIN") return true;
        if (!permissions || permissions.length === 0) return false;
        return permissions.includes(permission);
      },
      hasAnyPermission: (perms) => {
        const { hasPermission } = get();
        return perms.some((p) => hasPermission(p));
      },
    }),
    {
      name: "auth-storage",
      storage: typeof window !== "undefined" ? createJSONStorage(() => sessionStorage) : undefined,
      onRehydrateStorage: () => (state) => {
        if (state) {
          if (state.token && !isValidJwt(state.token)) {
            state.user = null;
            state.token = null;
            state.permissions = null;
            state.tenantId = null;
            state.tenantName = null;
            state.tenantDomain = null;
            state.isAuthenticated = false;
            return;
          }
          state.isAuthenticated = !!(state.user && state.token);
        }
      },
    }
  )
);

export function getStoredAuth(): {
  user: User | null;
  token: string | null;
  tenantId: number | null;
  tenantName: string | null;
  tenantDomain: string | null;
} {
  if (typeof window === "undefined") {
    return { user: null, token: null, tenantId: null, tenantName: null, tenantDomain: null };
  }
  try {
    const stored = sessionStorage.getItem("auth-storage");
    if (!stored) return { user: null, token: null, tenantId: null, tenantName: null, tenantDomain: null };
    const parsed = JSON.parse(stored);
    return {
      user: parsed?.state?.user ?? null,
      token: parsed?.state?.token ?? null,
      tenantId: parsed?.state?.tenantId ?? null,
      tenantName: parsed?.state?.tenantName ?? null,
      tenantDomain: parsed?.state?.tenantDomain ?? null,
    };
  } catch {
    return { user: null, token: null, tenantId: null, tenantName: null, tenantDomain: null };
  }
}

export function validateAndCleanAuth() {
  if (typeof window === "undefined") return;
  try {
    const { token } = getStoredAuth();
    if (token && !isValidJwt(token)) {
      sessionStorage.removeItem("auth-storage");
      sessionStorage.removeItem("sessionActive");
      window.location.href = "/login";
    }
  } catch {
    sessionStorage.removeItem("auth-storage");
    sessionStorage.removeItem("sessionActive");
    window.location.href = "/login";
  }
}
