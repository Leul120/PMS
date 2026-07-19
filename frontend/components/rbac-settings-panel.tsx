"use client";

import { useEffect, useMemo, useState } from "react";
import { authApi } from "@/lib/api";
import { useToast } from "@/hooks/use-toast";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import {
  Check,
  ChevronDown,
  Loader2,
  Plus,
  RotateCcw,
  Save,
  Search,
  Shield,
  Trash2,
} from "lucide-react";
import { cn } from "@/lib/utils";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Label } from "@/components/ui/label";

type RoleRow = {
  roleName: string;
  permissions: string[];
  customized: boolean;
  protectedRole?: boolean;
  roleFamily?: string;
};

const GROUP_LABELS: Record<string, string> = {
  vendors: "Vendors",
  rfq: "RFQs",
  bids: "Bids",
  po: "Purchase Orders",
  requisitions: "Requisitions",
  deliveries: "Deliveries",
  invoices: "Invoices",
  disputes: "Disputes",
  "three-way-match": "Three-way Match",
  scoring: "Scoring",
  inventory: "Inventory",
  users: "Users",
  analytics: "Analytics",
  reports: "Reports",
  audit: "Audit",
  compliance: "Compliance",
  settings: "Settings",
  workflows: "Workflows",
};

const ROLE_META: Record<string, { tone: string }> = {
  ADMIN: { tone: "bg-emerald-600" },
  OFFICER: { tone: "bg-sky-600" },
  MANAGER: { tone: "bg-violet-600" },
  DIRECTOR: { tone: "bg-amber-600" },
  AUDITOR: { tone: "bg-slate-600" },
  REQUESTER: { tone: "bg-teal-600" },
};

function familyTone(family?: string) {
  if (family === "VENDOR") return "bg-orange-600";
  if (family === "PLATFORM") return "bg-rose-600";
  return "bg-primary";
}

function groupPermissions(permissions: string[]) {
  const groups = new Map<string, string[]>();
  for (const perm of permissions) {
    const [group] = perm.split(":");
    const key = group || "other";
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key)!.push(perm);
  }
  return Array.from(groups.entries()).map(([key, perms]) => ({
    key,
    label: GROUP_LABELS[key] || key,
    permissions: perms.sort(),
  }));
}

function actionLabel(permission: string) {
  const action = permission.includes(":") ? permission.split(":").slice(1).join(":") : permission;
  return action
    .split("-")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

function sameSet(a: string[], b: string[]) {
  if (a.length !== b.length) return false;
  const left = new Set(a);
  return b.every((p) => left.has(p));
}

export function RbacSettingsPanel() {
  const { toast } = useToast();
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [roles, setRoles] = useState<RoleRow[]>([]);
  const [catalog, setCatalog] = useState<string[]>([]);
  const [selectedRole, setSelectedRole] = useState("");
  const [drafts, setDrafts] = useState<Record<string, string[]>>({});
  const [search, setSearch] = useState("");
  const [filter, setFilter] = useState<"all" | "on" | "off">("all");
  const [openGroups, setOpenGroups] = useState<Record<string, boolean>>({});
  const [createOpen, setCreateOpen] = useState(false);
  const [newRoleName, setNewRoleName] = useState("");
  const [newRoleFamily, setNewRoleFamily] = useState<"BUYER" | "VENDOR">("BUYER");
  const [creating, setCreating] = useState(false);

  const load = async () => {
    try {
      setLoading(true);
      const [rolesResp, catalogResp] = await Promise.all([
        authApi.getTenantRolesRbac(),
        authApi.getRbacCatalog(),
      ]);
      const nextRoles = rolesResp.roles || [];
      setRoles(nextRoles);
      setCatalog(catalogResp.allPermissions || []);
      const nextDrafts: Record<string, string[]> = {};
      nextRoles.forEach((r) => {
        nextDrafts[r.roleName] = [...(r.permissions || [])];
      });
      setDrafts(nextDrafts);
      setSelectedRole((prev) =>
        prev && nextRoles.some((r) => r.roleName === prev)
          ? prev
          : nextRoles[0]?.roleName || ""
      );
      const initialOpen: Record<string, boolean> = {};
      groupPermissions(catalogResp.allPermissions || []).forEach((g, i) => {
        initialOpen[g.key] = i < 3;
      });
      setOpenGroups(initialOpen);
    } catch (err) {
      toast({
        title: "Failed to load permissions",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const activeRole = roles.find((r) => r.roleName === selectedRole);
  const draft = drafts[selectedRole] || [];
  const dirty = activeRole ? !sameSet(draft, activeRole.permissions || []) : false;
  const coverage = catalog.length ? Math.round((draft.length / catalog.length) * 100) : 0;

  const groups = useMemo(() => {
    const q = search.trim().toLowerCase();
    const filtered = catalog.filter((p) => {
      const on = draft.includes(p);
      if (filter === "on" && !on) return false;
      if (filter === "off" && on) return false;
      if (!q) return true;
      return (
        p.toLowerCase().includes(q) ||
        actionLabel(p).toLowerCase().includes(q) ||
        (GROUP_LABELS[p.split(":")[0]] || "").toLowerCase().includes(q)
      );
    });
    return groupPermissions(filtered);
  }, [catalog, search, filter, draft]);

  const togglePermission = (permission: string) => {
    setDrafts((prev) => {
      const current = new Set(prev[selectedRole] || []);
      if (current.has(permission)) current.delete(permission);
      else current.add(permission);
      return { ...prev, [selectedRole]: Array.from(current).sort() };
    });
  };

  const setGroup = (permissions: string[], enabled: boolean) => {
    setDrafts((prev) => {
      const current = new Set(prev[selectedRole] || []);
      permissions.forEach((p) => {
        if (enabled) current.add(p);
        else current.delete(p);
      });
      return { ...prev, [selectedRole]: Array.from(current).sort() };
    });
  };

  const handleSave = async () => {
    if (!selectedRole) return;
    try {
      setSaving(true);
      await authApi.updateTenantRolePermissions(selectedRole, draft);
      toast({ title: "Permissions saved", description: `${selectedRole} updated.` });
      await load();
    } catch (err) {
      toast({
        title: "Failed to save",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  };

  const handleReset = async () => {
    if (!selectedRole) return;
    try {
      setSaving(true);
      await authApi.resetTenantRolePermissions(selectedRole);
      toast({ title: "Permissions cleared", description: `${selectedRole} permissions cleared for this tenant.` });
      await load();
    } catch (err) {
      toast({
        title: "Failed to reset",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  };

  const handleCreateRole = async () => {
    const name = newRoleName.trim().toUpperCase().replace(/[^A-Z0-9_]+/g, "_");
    if (!name) {
      toast({ title: "Role name required", variant: "destructive" });
      return;
    }
    try {
      setCreating(true);
      await authApi.createTenantRole(name, [], undefined, newRoleFamily);
      toast({ title: "Role created", description: `${name} (${newRoleFamily}) is ready — assign permissions and users.` });
      setCreateOpen(false);
      setNewRoleName("");
      setNewRoleFamily("BUYER");
      await load();
      setSelectedRole(name);
    } catch (err) {
      toast({
        title: "Failed to create role",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setCreating(false);
    }
  };

  const handleDeleteRole = async () => {
    if (!selectedRole || activeRole?.protectedRole) return;
    if (!confirm(`Delete role ${selectedRole}? Users must be reassigned first.`)) return;
    try {
      setSaving(true);
      await authApi.deleteTenantRole(selectedRole);
      toast({ title: "Role deleted", description: `${selectedRole} removed.` });
      setSelectedRole("");
      await load();
    } catch (err) {
      toast({
        title: "Failed to delete role",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <div className="flex h-72 items-center justify-center rounded-lg border border-border bg-card">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    );
  }

  if (!roles.length) {
    return (
      <div className="rounded-lg border border-border bg-card p-8 text-center space-y-3">
        <p className="text-sm text-muted-foreground">No roles yet. Create the first role for this organization.</p>
        <Button size="sm" className="h-9 text-xs" onClick={() => setCreateOpen(true)}>
          <Plus className="mr-1.5 h-3.5 w-3.5" />
          Create role
        </Button>
        <Dialog open={createOpen} onOpenChange={setCreateOpen}>
          <DialogContent className="sm:max-w-md">
            <DialogHeader>
              <DialogTitle className="text-sm">Create role</DialogTitle>
              <DialogDescription className="text-xs">
                Name must be uppercase letters, numbers, and underscores (e.g. PROCUREMENT_LEAD).
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-1.5 py-2">
              <Label className="text-xs">Role name</Label>
              <Input
                value={newRoleName}
                onChange={(e) => setNewRoleName(e.target.value)}
                placeholder="PROCUREMENT_LEAD"
                className="h-9 text-xs uppercase"
              />
              <Label className="text-xs pt-2 block">Context family</Label>
              <div className="flex gap-2">
                {(["BUYER", "VENDOR"] as const).map((f) => (
                  <Button
                    key={f}
                    type="button"
                    size="sm"
                    variant={newRoleFamily === f ? "default" : "outline"}
                    className="h-8 text-xs flex-1"
                    onClick={() => setNewRoleFamily(f)}
                  >
                    {f === "BUYER" ? "Procurement" : "Sales / Vendor"}
                  </Button>
                ))}
              </div>
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" size="sm" className="h-9 text-xs" onClick={() => setCreateOpen(false)}>
                Cancel
              </Button>
              <Button type="button" size="sm" className="h-9 text-xs" onClick={handleCreateRole} disabled={creating}>
                {creating ? <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" /> : <Plus className="mr-1.5 h-3.5 w-3.5" />}
                Create
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </div>
    );
  }

  const meta = ROLE_META[selectedRole] || { tone: familyTone(activeRole?.roleFamily) };

  return (
    <div className="overflow-hidden rounded-lg border border-border bg-card">
      <div className="border-b border-border bg-gradient-to-r from-secondary/80 to-card px-5 py-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold text-foreground">Roles & Permissions</h2>
            <p className="mt-1 max-w-xl text-xs text-muted-foreground">
              Create roles, then toggle what each can do. Users may need to sign in again after changes.
            </p>
          </div>
          <div className="flex items-center gap-2">
            {dirty && (
              <Badge variant="warning" className="animate-pulse text-[10px]">
                Unsaved changes
              </Badge>
            )}
            <Button type="button" size="sm" className="h-8 text-xs" onClick={() => setCreateOpen(true)}>
              <Plus className="mr-1.5 h-3.5 w-3.5" />
              Create role
            </Button>
          </div>
        </div>
      </div>

      <div className="flex gap-2 overflow-x-auto border-b border-border px-4 py-3">
        {roles.map((role) => {
          const selected = role.roleName === selectedRole;
          const count = (drafts[role.roleName] || role.permissions || []).length;
          const tone = ROLE_META[role.roleName]?.tone || familyTone(role.roleFamily);
          return (
            <button
              key={role.roleName}
              type="button"
              onClick={() => setSelectedRole(role.roleName)}
              className={cn(
                "group relative flex min-w-[148px] flex-shrink-0 items-center gap-3 rounded-lg border px-3 py-2.5 text-left transition-all",
                selected
                  ? "border-primary/40 bg-primary/5 shadow-sm ring-1 ring-primary/20"
                  : "border-border bg-background hover:border-primary/30 hover:bg-muted/40"
              )}
            >
              <span
                className={cn(
                  "flex h-9 w-9 items-center justify-center rounded-full text-xs font-semibold text-white",
                  tone
                )}
              >
                {role.roleName.slice(0, 2)}
              </span>
              <span className="min-w-0">
                <span className="flex items-center gap-1.5">
                  <span className="text-xs font-semibold text-foreground">{role.roleName}</span>
                  {role.customized && (
                    <span className="rounded bg-amber-100 px-1 py-px text-[9px] font-medium text-amber-800">
                      Custom
                    </span>
                  )}
                </span>
                <span className="mt-0.5 block text-[10px] text-muted-foreground">
                  {role.roleFamily || "BUYER"} · {count} permissions
                </span>
              </span>
              {selected && (
                <Check className="absolute right-2 top-2 h-3.5 w-3.5 text-primary" />
              )}
            </button>
          );
        })}
      </div>

      <div className="space-y-4 p-5">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="flex items-start gap-3">
            <div className={cn("mt-0.5 flex h-10 w-10 items-center justify-center rounded-full text-white", meta.tone)}>
              <Shield className="h-4 w-4" />
            </div>
            <div>
              <h3 className="text-base font-semibold text-foreground">{selectedRole}</h3>
              <p className="text-xs text-muted-foreground">
                {(activeRole?.roleFamily || "BUYER") === "VENDOR"
                  ? "Sales / vendor context"
                  : "Procurement context"}
                {" · "}
                toggle permissions below
              </p>
              {!activeRole?.protectedRole && (
                <div className="mt-2 flex gap-1.5">
                  {(["BUYER", "VENDOR"] as const).map((f) => (
                    <Button
                      key={f}
                      type="button"
                      size="sm"
                      variant={(activeRole?.roleFamily || "BUYER") === f ? "default" : "outline"}
                      className="h-7 text-[10px]"
                      disabled={saving}
                      onClick={async () => {
                        try {
                          setSaving(true);
                          await authApi.updateTenantRoleFamily(selectedRole, f);
                          toast({ title: "Family updated", description: `${selectedRole} → ${f}` });
                          await load();
                        } catch (err) {
                          toast({
                            title: "Failed to update family",
                            description: err instanceof Error ? err.message : "Please try again.",
                            variant: "destructive",
                          });
                        } finally {
                          setSaving(false);
                        }
                      }}
                    >
                      {f === "BUYER" ? "Procurement" : "Sales"}
                    </Button>
                  ))}
                </div>
              )}
              <div className="mt-2 flex items-center gap-2">
                <div className="h-1.5 w-28 overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full rounded-full bg-primary transition-all duration-300"
                    style={{ width: `${coverage}%` }}
                  />
                </div>
                <span className="text-[10px] text-muted-foreground">
                  {draft.length}/{catalog.length} · {coverage}%
                </span>
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="relative">
              <Search className="absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search…"
                className="h-9 w-48 border-border pl-8 text-xs"
              />
            </div>
            <div className="flex rounded-md border border-border p-0.5">
              {([
                ["all", "All"],
                ["on", "On"],
                ["off", "Off"],
              ] as const).map(([key, label]) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => setFilter(key)}
                  className={cn(
                    "rounded px-2.5 py-1.5 text-[11px] font-medium transition-colors",
                    filter === key
                      ? "bg-primary text-primary-foreground"
                      : "text-muted-foreground hover:text-foreground"
                  )}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>
        </div>

        <div className="space-y-2">
          {groups.length === 0 ? (
            <div className="rounded-lg border border-dashed border-border py-12 text-center text-sm text-muted-foreground">
              No permissions match your filters.
            </div>
          ) : (
            groups.map((group) => {
              const enabled = group.permissions.filter((p) => draft.includes(p)).length;
              const open = openGroups[group.key] ?? true;
              const allOn = enabled === group.permissions.length;
              return (
                <div
                  key={group.key}
                  className="overflow-hidden rounded-lg border border-border transition-shadow hover:shadow-sm"
                >
                  <div className="flex items-center gap-2 bg-muted/40 px-3 py-2.5">
                    <button
                      type="button"
                      className="flex min-w-0 flex-1 items-center gap-2 text-left"
                      onClick={() =>
                        setOpenGroups((prev) => ({ ...prev, [group.key]: !open }))
                      }
                    >
                      <ChevronDown
                        className={cn(
                          "h-4 w-4 shrink-0 text-muted-foreground transition-transform",
                          !open && "-rotate-90"
                        )}
                      />
                      <span className="text-sm font-medium text-foreground">{group.label}</span>
                      <span className="rounded-full bg-background px-2 py-0.5 text-[10px] text-muted-foreground">
                        {enabled}/{group.permissions.length}
                      </span>
                    </button>
                    <div className="flex gap-1">
                      <button
                        type="button"
                        onClick={() => setGroup(group.permissions, true)}
                        className="rounded px-2 py-1 text-[10px] font-medium text-primary hover:bg-primary/10"
                      >
                        All on
                      </button>
                      <button
                        type="button"
                        onClick={() => setGroup(group.permissions, false)}
                        className="rounded px-2 py-1 text-[10px] font-medium text-muted-foreground hover:bg-muted"
                      >
                        All off
                      </button>
                    </div>
                  </div>

                  {open && (
                    <div className="flex flex-wrap gap-2 p-3">
                      {group.permissions.map((permission) => {
                        const on = draft.includes(permission);
                        return (
                          <button
                            key={permission}
                            type="button"
                            onClick={() => togglePermission(permission)}
                            title={permission}
                            className={cn(
                              "inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs transition-all",
                              on
                                ? "border-primary/30 bg-primary text-primary-foreground shadow-sm"
                                : "border-border bg-background text-muted-foreground hover:border-primary/40 hover:text-foreground"
                            )}
                          >
                            {on && <Check className="h-3 w-3" />}
                            {actionLabel(permission)}
                          </button>
                        );
                      })}
                      {allOn && (
                        <span className="self-center text-[10px] text-muted-foreground">Full access</span>
                      )}
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      </div>

      <div
        className={cn(
          "sticky bottom-0 flex flex-wrap items-center justify-between gap-3 border-t border-border px-5 py-3 transition-colors",
          dirty ? "bg-amber-50/90 backdrop-blur" : "bg-card"
        )}
      >
        <p className="text-xs text-muted-foreground">
          {dirty
            ? "You have unsaved permission changes for this role."
            : activeRole?.customized
              ? "This role uses custom tenant permissions."
              : "Not customized for this tenant yet — save to lock in permissions."}
        </p>
        <div className="flex gap-2">
          {!activeRole?.protectedRole && (
            <Button
              type="button"
              size="sm"
              variant="outline"
              className="h-9 text-xs text-destructive hover:text-destructive"
              onClick={handleDeleteRole}
              disabled={saving}
            >
              <Trash2 className="mr-1.5 h-3.5 w-3.5" />
              Delete role
            </Button>
          )}
          <Button
            type="button"
            size="sm"
            variant="outline"
            className="h-9 text-xs"
            onClick={handleReset}
            disabled={saving || (!activeRole?.customized && !dirty)}
          >
            <RotateCcw className="mr-1.5 h-3.5 w-3.5" />
            Clear permissions
          </Button>
          <Button
            type="button"
            size="sm"
            className="h-9 text-xs"
            onClick={handleSave}
            disabled={saving || !dirty}
          >
            {saving ? (
              <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />
            ) : (
              <Save className="mr-1.5 h-3.5 w-3.5" />
            )}
            Save {selectedRole}
          </Button>
        </div>
      </div>

      <Dialog open={createOpen} onOpenChange={setCreateOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="text-sm">Create role</DialogTitle>
            <DialogDescription className="text-xs">
              Name must be uppercase letters, numbers, and underscores (e.g. PROCUREMENT_LEAD).
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-1.5 py-2">
            <Label className="text-xs">Role name</Label>
            <Input
              value={newRoleName}
              onChange={(e) => setNewRoleName(e.target.value)}
              placeholder="PROCUREMENT_LEAD"
              className="h-9 text-xs uppercase"
              onKeyDown={(e) => {
                if (e.key === "Enter") handleCreateRole();
              }}
            />
            <Label className="text-xs pt-2 block">Context family</Label>
            <div className="flex gap-2">
              {(["BUYER", "VENDOR"] as const).map((f) => (
                <Button
                  key={f}
                  type="button"
                  size="sm"
                  variant={newRoleFamily === f ? "default" : "outline"}
                  className="h-8 text-xs flex-1"
                  onClick={() => setNewRoleFamily(f)}
                >
                  {f === "BUYER" ? "Procurement" : "Sales / Vendor"}
                </Button>
              ))}
            </div>
          </div>
          <DialogFooter>
            <Button type="button" variant="outline" size="sm" className="h-9 text-xs" onClick={() => setCreateOpen(false)}>
              Cancel
            </Button>
            <Button type="button" size="sm" className="h-9 text-xs" onClick={handleCreateRole} disabled={creating}>
              {creating ? <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" /> : <Plus className="mr-1.5 h-3.5 w-3.5" />}
              Create
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
