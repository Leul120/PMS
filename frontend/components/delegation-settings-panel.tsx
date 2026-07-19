"use client";

import { useEffect, useState } from "react";
import { authApi, delegationApi, type DelegationDto } from "@/lib/api";
import { useAuthStore } from "@/lib/auth-store";
import { useToast } from "@/hooks/use-toast";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Loader2, Plus, UserMinus } from "lucide-react";

export function DelegationSettingsPanel() {
  const { toast } = useToast();
  const user = useAuthStore((s) => s.user);
  const [rows, setRows] = useState<DelegationDto[]>([]);
  const [roles, setRoles] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [delegateUserId, setDelegateUserId] = useState("");
  const [delegatedRole, setDelegatedRole] = useState("");
  const [entityType, setEntityType] = useState("ALL");

  async function load() {
    try {
      setLoading(true);
      const [dels, catalog] = await Promise.all([
        delegationApi.list().catch(() => []),
        authApi.getRbacCatalog().catch(() => null),
      ]);
      setRows(Array.isArray(dels) ? dels : []);
      const roleNames =
        (catalog as any)?.roles?.map((r: any) => r.name || r.roleName).filter(Boolean) ||
        (catalog as any)?.rolePermissions?.map((r: any) => r.role || r.roleName).filter(Boolean) ||
        [];
      setRoles(Array.from(new Set(roleNames as string[])).sort());
    } catch (err) {
      toast({
        title: "Failed to load delegations",
        description: err instanceof Error ? err.message : "Unknown error",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    load();
  }, []);

  async function createDelegation() {
    const delegateId = Number(delegateUserId);
    if (!Number.isFinite(delegateId) || delegateId <= 0) {
      toast({ title: "Enter a valid delegate user ID", variant: "destructive" });
      return;
    }
    if (!delegatedRole) {
      toast({ title: "Select a delegated role", variant: "destructive" });
      return;
    }
    const delegatorUserId = Number(user?.id || user?.userId);
    if (!Number.isFinite(delegatorUserId)) {
      toast({ title: "Not signed in", variant: "destructive" });
      return;
    }
    try {
      setSaving(true);
      await delegationApi.create({
        delegatorUserId,
        delegateUserId: delegateId,
        delegatedRole,
        entityType: entityType === "ALL" ? undefined : entityType,
      });
      toast({ title: "Delegation created" });
      setDelegateUserId("");
      await load();
    } catch (err) {
      toast({
        title: "Could not create delegation",
        description: err instanceof Error ? err.message : "Unknown error",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  async function deactivate(id: number) {
    try {
      await delegationApi.deactivate(id);
      toast({ title: "Delegation deactivated" });
      await load();
    } catch (err) {
      toast({
        title: "Could not deactivate",
        description: err instanceof Error ? err.message : "Unknown error",
        variant: "destructive",
      });
    }
  }

  if (loading) {
    return (
      <div className="flex justify-center py-10">
        <Loader2 className="h-5 w-5 animate-spin text-gray-400" />
      </div>
    );
  }

  return (
    <div className="space-y-4 border border-gray-200 rounded p-4">
      <div>
        <h3 className="text-sm font-medium text-gray-900">Approval delegations</h3>
        <p className="text-xs text-gray-500 mt-0.5">
          Let another user approve on your behalf for a specific role (out-of-office / cover).
        </p>
      </div>

      <div className="grid gap-3 md:grid-cols-4 items-end">
        <div className="space-y-1">
          <Label className="text-xs">Delegate user ID</Label>
          <Input
            value={delegateUserId}
            onChange={(e) => setDelegateUserId(e.target.value)}
            placeholder="e.g. 5"
            className="h-8 text-xs"
          />
        </div>
        <div className="space-y-1">
          <Label className="text-xs">Act as role</Label>
          <Select value={delegatedRole} onValueChange={setDelegatedRole}>
            <SelectTrigger className="h-8 text-xs">
              <SelectValue placeholder="Select role" />
            </SelectTrigger>
            <SelectContent>
              {(roles.length ? roles : ["MANAGER", "DIRECTOR", "ADMIN"]).map((r) => (
                <SelectItem key={r} value={r} className="text-xs">
                  {r}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <div className="space-y-1">
          <Label className="text-xs">Scope</Label>
          <Select value={entityType} onValueChange={setEntityType}>
            <SelectTrigger className="h-8 text-xs">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL" className="text-xs">All documents</SelectItem>
              <SelectItem value="REQUISITION" className="text-xs">Requisitions</SelectItem>
              <SelectItem value="PURCHASE_ORDER" className="text-xs">Purchase orders</SelectItem>
            </SelectContent>
          </Select>
        </div>
        <Button size="sm" className="h-8 text-xs gap-1" disabled={saving} onClick={createDelegation}>
          {saving ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Plus className="h-3.5 w-3.5" />}
          Add
        </Button>
      </div>

      <div className="border border-gray-100 rounded divide-y">
        {rows.length === 0 ? (
          <p className="text-xs text-gray-500 p-3">No delegations yet.</p>
        ) : (
          rows.map((d) => (
            <div key={d.id} className="flex items-center justify-between gap-3 px-3 py-2 text-xs">
              <div>
                <p className="font-medium text-gray-800">
                  User #{d.delegatorUserId} → #{d.delegateUserId} as {d.delegatedRole}
                </p>
                <p className="text-gray-500">
                  {d.entityType || "ALL"} · {d.active ? "Active" : "Inactive"}
                </p>
              </div>
              {d.active && (
                <Button
                  size="sm"
                  variant="outline"
                  className="h-7 text-[11px] gap-1"
                  onClick={() => deactivate(d.id)}
                >
                  <UserMinus className="h-3 w-3" />
                  Deactivate
                </Button>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}
