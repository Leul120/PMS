"use client";

import { ReactNode, useEffect } from "react";
import { useRouter } from "next/navigation";
import { useAuthStore, UserRole, isVendorRole } from "@/lib/auth-store";

/** Authenticated-only page guard (profile, notifications, etc.). */
export function RequireAuth({ children }: { children: ReactNode }) {
  const router = useRouter();
  const { user, isAuthenticated } = useAuthStore();

  useEffect(() => {
    if (!isAuthenticated) {
      router.replace("/login");
    }
  }, [isAuthenticated, router]);

  if (!isAuthenticated || !user) return null;
  return <>{children}</>;
}

interface RequireRoleProps {
  children: ReactNode;
  /** Prefer RequireAccess with permissions. Kept for platform-only pages (e.g. SUPER_ADMIN). */
  allowedRoles: string[];
}

/**
 * Page-level role guard (prefer RequireAccess for feature pages).
 */
export function RequireRole({ children, allowedRoles }: RequireRoleProps) {
  const router = useRouter();
  const { user, hasRole, isAuthenticated, hasPermission, permissions, roleFamily } = useAuthStore();

  const userRole = user?.role || user?.roleName;
  const allowed = isAuthenticated && !!user && hasRole(allowedRoles);

  useEffect(() => {
    if (!isAuthenticated) {
      router.replace("/login");
      return;
    }
    if (user && !hasRole(allowedRoles)) {
      router.replace(getHomePath(userRole, permissions, hasPermission, roleFamily));
    }
  }, [isAuthenticated, user, allowedRoles, hasRole, router, userRole, permissions, hasPermission, roleFamily]);

  if (!allowed) return null;
  return <>{children}</>;
}

interface RequireAccessProps {
  children: ReactNode;
  permission: string;
  /** Optional: also allow if user has any of these permissions */
  anyOf?: string[];
}

/** Page guard by permission (from login JWT). SUPER_ADMIN always passes. */
export function RequireAccess({ children, permission, anyOf = [] }: RequireAccessProps) {
  const router = useRouter();
  const { user, hasPermission, hasAnyPermission, isAuthenticated, permissions, roleFamily } = useAuthStore();
  const userRole = user?.role || user?.roleName;

  const allowed =
    isAuthenticated &&
    !!user &&
    (hasPermission(permission) || (anyOf.length > 0 && hasAnyPermission(anyOf)));

  useEffect(() => {
    if (!isAuthenticated) {
      router.replace("/login");
      return;
    }
    if (user && !allowed) {
      router.replace(getHomePath(userRole, permissions, hasPermission, roleFamily));
    }
  }, [isAuthenticated, user, allowed, router, userRole, permissions, hasPermission, roleFamily]);

  if (!allowed) return null;
  return <>{children}</>;
}

interface RequirePermissionProps {
  children: ReactNode;
  permission: string;
  fallback?: ReactNode;
}

export function RequirePermission({ children, permission, fallback = null }: RequirePermissionProps) {
  const { user, hasPermission, isAuthenticated } = useAuthStore();
  if (!isAuthenticated || !user) return null;
  if (!hasPermission(permission)) return <>{fallback}</>;
  return <>{children}</>;
}

/** Permission-aware home path — permission-shaped dashboard URLs (not role names). */
export function getHomePath(
  role: string | undefined,
  permissions: string[] | null | undefined,
  hasPermissionFn?: (p: string) => boolean,
  roleFamily?: string | null
): string {
  const r = (role || "").toUpperCase();
  if (r === "SUPER_ADMIN") return "/";
  if (isVendorRole(r, roleFamily)) return "/dashboard/sales";

  const can = (p: string) =>
    hasPermissionFn ? hasPermissionFn(p) : !!permissions?.includes(p);

  if (can("users:create") && can("settings:update")) return "/dashboard/admin";
  if (can("analytics:read") && can("po:approve")) return "/dashboard/approvals";
  if (can("po:approve") && can("requisitions:approve")) return "/dashboard/executive";
  if (can("audit:read")) return "/dashboard/compliance";
  if (can("rfq:create") || can("po:create")) return "/dashboard/ops";
  if (can("requisitions:create") && !can("po:create")) return "/requisitions";
  if (can("po:read")) return "/procurement";
  return "/";
}

/** @deprecated Use getHomePath — kept for call sites that still pass a role only. */
export function getDashboardByRole(role: UserRole): string {
  return getHomePath(role, null);
}

export function useRoleRedirect() {
  const router = useRouter();
  const { user, permissions, hasPermission, roleFamily } = useAuthStore();

  const redirectToDashboard = () => {
    if (user) {
      const userRole = user.role || user.roleName;
      router.push(getHomePath(userRole, permissions, hasPermission, roleFamily));
    }
  };

  return { redirectToDashboard, getDashboardByRole, getHomePath };
}
