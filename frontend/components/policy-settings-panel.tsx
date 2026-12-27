"use client";

import { useEffect, useState } from "react";
import { policyApi, type PolicyRuleDto, type PolicyRuleRequest } from "@/lib/api";
import { formatMoney } from "@/lib/format";
import { useAuthStore } from "@/lib/auth-store";
import { useToast } from "@/hooks/use-toast";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Checkbox } from "@/components/ui/checkbox";
import { Badge } from "@/components/ui/badge";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Loader2, Plus, Shield, ShieldOff, FileWarning } from "lucide-react";

const RULE_TYPES: Array<{ value: string; label: string; desc: string }> = [
  { value: "AMOUNT_LIMIT", label: "Amount Limit", desc: "Triggers when a document's amount falls in the matched range." },
  { value: "CATEGORY_BLOCK", label: "Category Block", desc: "Triggers for spend in a specific category." },
  { value: "VENDOR_REQUIRED", label: "Vendor Required", desc: "Requires an approved vendor / active contract." },
  { value: "MAVERICK_THRESHOLD", label: "Maverick Spend", desc: "Flags off-contract spend above a threshold." },
];

const ACTIONS: Array<{ value: string; label: string; className: string }> = [
  { value: "BLOCK", label: "Block", className: "bg-red-100 text-red-700" },
  { value: "WARN", label: "Warn", className: "bg-amber-100 text-amber-700" },
  { value: "HOLD", label: "Hold", className: "bg-blue-100 text-blue-700" },
];

function actionBadge(action: string) {
  const meta = ACTIONS.find((a) => a.value === action) || { label: action, className: "bg-gray-100 text-gray-600" };
  return (
    <span className={`inline-flex px-1.5 py-0.5 rounded text-[10px] font-medium ${meta.className}`}>
      {meta.label}
    </span>
  );
}

function ruleTypeLabel(ruleType: string) {
  return RULE_TYPES.find((t) => t.value === ruleType)?.label || ruleType?.replace(/_/g, " ") || "—";
}

function emptyForm(): PolicyRuleRequest {
  return {
    name: "",
    ruleType: "AMOUNT_LIMIT",
    action: "WARN",
    active: true,
    matchAmountMin: undefined,
    matchAmountMax: undefined,
    matchCategory: "",
    matchDepartment: "",
    matchCostCenter: "",
    requireContract: false,
    message: "",
  };
}

function moneyLabel(n: number | undefined) {
  if (n == null) return "—";
  return formatMoney(n);
}

export function PolicySettingsPanel() {
  const { toast } = useToast();
  const hasPermission = useAuthStore((s) => s.hasPermission);
  const canManage = hasPermission("policies:manage");

  const [rules, setRules] = useState<PolicyRuleDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [showInactive, setShowInactive] = useState(false);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<PolicyRuleDto | null>(null);
  const [formData, setFormData] = useState<PolicyRuleRequest>(emptyForm());
  const [saving, setSaving] = useState(false);

  async function load() {
    try {
      setLoading(true);
      const data = await policyApi.list(!showInactive);
      setRules(data || []);
    } catch (err) {
      toast({
        title: "Failed to load policies",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [showInactive]);

  function openCreate() {
    setEditing(null);
    setFormData(emptyForm());
    setDialogOpen(true);
  }

  function openEdit(rule: PolicyRuleDto) {
    setEditing(rule);
    setFormData({
      name: rule.name || "",
      ruleType: rule.ruleType,
      action: rule.action,
      active: rule.active !== false,
      matchAmountMin: rule.matchAmountMin,
      matchAmountMax: rule.matchAmountMax,
      matchCategory: rule.matchCategory || "",
      matchDepartment: rule.matchDepartment || "",
      matchCostCenter: rule.matchCostCenter || "",
      requireContract: rule.requireContract || false,
      message: rule.message || "",
    });
    setDialogOpen(true);
  }

  async function handleSave(e: React.FormEvent) {
    e.preventDefault();
    try {
      setSaving(true);
      const payload: PolicyRuleRequest = {
        ...formData,
        name: formData.name.trim(),
        matchAmountMin:
          formData.matchAmountMin === undefined || Number.isNaN(Number(formData.matchAmountMin))
            ? undefined
            : Number(formData.matchAmountMin),
        matchAmountMax:
          formData.matchAmountMax === undefined || Number.isNaN(Number(formData.matchAmountMax))
            ? undefined
            : Number(formData.matchAmountMax),
        matchCategory: formData.matchCategory?.trim() || undefined,
        matchDepartment: formData.matchDepartment?.trim() || undefined,
        matchCostCenter: formData.matchCostCenter?.trim() || undefined,
        message: formData.message?.trim() || undefined,
      };
      if (editing) {
        await policyApi.update(editing.id, payload);
        toast({ title: "Policy updated" });
      } else {
        await policyApi.create(payload);
        toast({ title: "Policy created" });
      }
      setDialogOpen(false);
      setEditing(null);
      setFormData(emptyForm());
      load();
    } catch (err) {
      toast({
        title: "Failed to save policy",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  async function handleDeactivate(rule: PolicyRuleDto) {
    try {
      await policyApi.deactivate(rule.id);
      toast({ title: "Policy deactivated" });
      load();
    } catch (err) {
      toast({
        title: "Failed to deactivate policy",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    }
  }

  return (
    <div className="border border-gray-200 rounded overflow-hidden">
      <div className="flex items-center justify-between px-4 py-3 border-b border-gray-100">
        <div>
          <p className="text-sm font-medium text-gray-700 flex items-center gap-2">
            <Shield className="h-4 w-4" />
            Procurement Policies
          </p>
          <p className="text-[11px] text-gray-500 mt-0.5">
            Guardrails evaluated on requisitions and purchase orders — amount limits, blocked categories, vendor/contract requirements, and maverick spend.
          </p>
        </div>
        <div className="flex items-center gap-2 flex-shrink-0">
          <Button
            variant="outline"
            size="sm"
            className="h-8 text-xs"
            onClick={() => setShowInactive((v) => !v)}
          >
            {showInactive ? "Showing all" : "Active only"}
          </Button>
          {canManage && (
            <Button size="sm" className="h-8 text-xs gap-1.5" onClick={openCreate}>
              <Plus className="h-3.5 w-3.5" /> New Rule
            </Button>
          )}
        </div>
      </div>

      <div className="divide-y divide-gray-100">
        {loading ? (
          <div className="flex justify-center py-10">
            <Loader2 className="h-5 w-5 animate-spin text-gray-400" />
          </div>
        ) : rules.length === 0 ? (
          <div className="text-center py-10">
            <FileWarning className="h-6 w-6 text-gray-300 mx-auto mb-2" />
            <p className="text-xs font-medium text-gray-500">No policy rules yet.</p>
            <p className="text-[10px] text-gray-400 mt-0.5">
              {canManage ? "Create a rule to enforce spend guardrails automatically." : "No procurement policies have been configured."}
            </p>
          </div>
        ) : (
          rules.map((rule) => (
            <div key={rule.id} className="flex items-start justify-between gap-3 px-4 py-3">
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2 flex-wrap">
                  <p className="text-xs font-medium text-gray-900">{rule.name}</p>
                  {actionBadge(rule.action)}
                  <span className="text-[10px] text-gray-400">{ruleTypeLabel(rule.ruleType)}</span>
                  {!rule.active && (
                    <Badge variant="secondary" className="text-[10px]">Inactive</Badge>
                  )}
                </div>
                <div className="mt-1 flex flex-wrap gap-x-3 gap-y-0.5 text-[11px] text-gray-500">
                  {(rule.matchAmountMin != null || rule.matchAmountMax != null) && (
                    <span>Amount: {moneyLabel(rule.matchAmountMin)} – {moneyLabel(rule.matchAmountMax)}</span>
                  )}
                  {rule.matchCategory && <span>Category: {rule.matchCategory}</span>}
                  {rule.matchDepartment && <span>Department: {rule.matchDepartment}</span>}
                  {rule.matchCostCenter && <span>Cost center: {rule.matchCostCenter}</span>}
                  {rule.requireContract && <span>Requires active contract</span>}
                </div>
                {rule.message && (
                  <p className="mt-1 text-[11px] text-gray-600 italic">&ldquo;{rule.message}&rdquo;</p>
                )}
              </div>
              {canManage && (
                <div className="flex items-center gap-1 flex-shrink-0">
                  <Button variant="ghost" size="sm" className="h-7 text-[11px]" onClick={() => openEdit(rule)}>
                    Edit
                  </Button>
                  {rule.active && (
                    <Button
                      variant="ghost"
                      size="sm"
                      className="h-7 text-[11px] text-red-600 hover:text-red-700 gap-1"
                      onClick={() => handleDeactivate(rule)}
                    >
                      <ShieldOff className="h-3 w-3" />
                      Deactivate
                    </Button>
                  )}
                </div>
              )}
            </div>
          ))
        )}
      </div>

      {canManage && (
        <Dialog open={dialogOpen} onOpenChange={setDialogOpen}>
          <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto rounded">
            <DialogHeader>
              <DialogTitle className="text-sm font-semibold">{editing ? "Edit Policy Rule" : "New Policy Rule"}</DialogTitle>
              <DialogDescription className="text-xs">
                Rules run automatically against requisitions and purchase orders that match the criteria below.
              </DialogDescription>
            </DialogHeader>
            <form onSubmit={handleSave} className="space-y-3">
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Name *</Label>
                <Input
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                  placeholder="e.g. High-value PO amount limit"
                  required
                  className="h-8 text-xs border-gray-200"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Rule type *</Label>
                  <Select
                    value={formData.ruleType}
                    onValueChange={(value) => setFormData({ ...formData, ruleType: value })}
                  >
                    <SelectTrigger className="h-8 text-xs border-gray-200">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {RULE_TYPES.map((t) => (
                        <SelectItem key={t.value} value={t.value} className="text-xs">
                          {t.label}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <p className="text-[10px] text-gray-400">
                    {RULE_TYPES.find((t) => t.value === formData.ruleType)?.desc}
                  </p>
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Action *</Label>
                  <Select
                    value={formData.action}
                    onValueChange={(value) => setFormData({ ...formData, action: value })}
                  >
                    <SelectTrigger className="h-8 text-xs border-gray-200">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {ACTIONS.map((a) => (
                        <SelectItem key={a.value} value={a.value} className="text-xs">
                          {a.label}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <p className="text-[10px] text-gray-400">
                    Block prevents submission, Warn shows a caution, Hold requires override approval.
                  </p>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Amount min</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={formData.matchAmountMin ?? ""}
                    onChange={(e) =>
                      setFormData({
                        ...formData,
                        matchAmountMin: e.target.value === "" ? undefined : Number(e.target.value),
                      })
                    }
                    placeholder="No minimum"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Amount max</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={formData.matchAmountMax ?? ""}
                    onChange={(e) =>
                      setFormData({
                        ...formData,
                        matchAmountMax: e.target.value === "" ? undefined : Number(e.target.value),
                      })
                    }
                    placeholder="No maximum"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>

              <div className="grid grid-cols-3 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Department</Label>
                  <Input
                    value={formData.matchDepartment || ""}
                    onChange={(e) => setFormData({ ...formData, matchDepartment: e.target.value })}
                    placeholder="Any"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Category</Label>
                  <Input
                    value={formData.matchCategory || ""}
                    onChange={(e) => setFormData({ ...formData, matchCategory: e.target.value })}
                    placeholder="Any"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Cost center</Label>
                  <Input
                    value={formData.matchCostCenter || ""}
                    onChange={(e) => setFormData({ ...formData, matchCostCenter: e.target.value })}
                    placeholder="Any"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>

              <div className="flex items-center gap-2">
                <Checkbox
                  id="policy-require-contract"
                  checked={formData.requireContract || false}
                  onCheckedChange={(v) => setFormData({ ...formData, requireContract: !!v })}
                />
                <Label htmlFor="policy-require-contract" className="text-xs font-medium">
                  Require an active contract
                </Label>
              </div>

              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Message</Label>
                <Textarea
                  value={formData.message || ""}
                  onChange={(e) => setFormData({ ...formData, message: e.target.value })}
                  placeholder="Shown to the requester when this rule triggers"
                  className="text-xs border-gray-200 min-h-[60px]"
                />
              </div>

              {editing && (
                <div className="flex items-center gap-2">
                  <Checkbox
                    id="policy-active"
                    checked={formData.active !== false}
                    onCheckedChange={(v) => setFormData({ ...formData, active: !!v })}
                  />
                  <Label htmlFor="policy-active" className="text-xs font-medium">Active</Label>
                </div>
              )}

              <DialogFooter className="gap-2 sm:gap-0 pt-1">
                <Button type="button" variant="outline" size="sm" className="h-8 text-xs" onClick={() => setDialogOpen(false)}>
                  Cancel
                </Button>
                <Button type="submit" size="sm" className="h-8 text-xs" disabled={saving || !formData.name.trim()}>
                  {saving && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                  {editing ? "Save Changes" : "Create Rule"}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>
      )}
    </div>
  );
}
