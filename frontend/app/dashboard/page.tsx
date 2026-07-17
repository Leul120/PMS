"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { useAuthStore } from "@/lib/auth-store";
import { getHomePath } from "@/components/require-role";

export default function DashboardRedirect() {
  const router = useRouter();
  const user = useAuthStore((state) => state.user);
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated);
  const permissions = useAuthStore((state) => state.permissions);
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const roleFamily = useAuthStore((state) => state.roleFamily);

  useEffect(() => {
    if (!isAuthenticated) {
      router.replace("/login");
      return;
    }
    const role = user?.role || user?.roleName;
    router.replace(getHomePath(role, permissions, hasPermission, roleFamily));
  }, [isAuthenticated, user, router, permissions, hasPermission, roleFamily]);

  return null;
}
