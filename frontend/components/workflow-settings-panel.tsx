"use client";

import { useEffect, useMemo, useState } from "react";
import {
  authApi,
  workflowApi,
  type WorkflowDefinitionDto,
  type WorkflowStepDto,
} from "@/lib/api";
import { formatMoney as formatMoneyLib } from "@/lib/format";
import { useToast } from "@/hooks/use-toast";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Badge } from "@/components/ui/badge";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  ArrowDown,
  ArrowUp,
  BellRing,
  ClipboardList,
  Loader2,
  Package,
  Plus,
  Save,
  ShoppingCart,
  Sparkles,
  Trash2,
} from "lucide-react";
import { cn } from "@/lib/utils";

const KNOWN_ENTITY_META: Record<
  string,
  {
    title: string;
    description: string;
    amountHint: string;
    icon: typeof ClipboardList;
    defaultMode: "SEQUENTIAL" | "TIER" | "PARALLEL";
  }
> = {
  REQUISITION: {
    title: "Requisitions",
    description: "Configure who must approve purchase requests and in what order.",
    amountHint: "Amounts below this skip the approval chain entirely.",
    icon: ClipboardList,
    defaultMode: "SEQUENTIAL",
  },
  PURCHASE_ORDER: {
    title: "Purchase Orders",
    description: "Configure PO approvals — single tier or a multi-step chain.",
    amountHint: "POs below this amount skip approval entirely.",
    icon: ShoppingCart,
    defaultMode: "TIER",
  },
  INVENTORY_ADJUSTMENT: {
    title: "Inventory Adjustments",
    description: "Configure stock-adjustment approvals by impact amount.",
    amountHint: "Adjustments below this impact skip the approval gate.",
    icon: Package,
    defaultMode: "TIER",
  },
};

function entityMeta(entityType: string) {
  return KNOWN_ENTITY_META[entityType] || {
    title: entityType.replace(/_/g, " "),
    description: "Tenant-defined workflow. Configure its approval chain, thresholds, and SLA rules.",
    amountHint: "Optional. Leave blank when every amount requires this workflow.",
    icon: Package,
    defaultMode: "" as "SEQUENTIAL" | "TIER" | "PARALLEL" | "",
  };
}

function emptyStep(order: number, defaultRole = ""): WorkflowStepDto {
  return {
    stepOrder: order,
    approverRole: defaultRole,
    triggerMinAmount: 0,
    label: "",
    matchDepartment: "",
    matchCategory: "",
    matchCostCenter: "",
  };
}

function normalizeDefinition(def: WorkflowDefinitionDto, defaultRole = ""): WorkflowDefinitionDto {
  const steps = [...(def.steps || [])]
    .sort((a, b) => (a.stepOrder ?? 0) - (b.stepOrder ?? 0))
    .map((s, i) => ({
      stepOrder: i + 1,
      approverRole: s.approverRole || defaultRole,
      triggerMinAmount: s.triggerMinAmount ?? 0,
      label: s.label || "",
      matchDepartment: s.matchDepartment || "",
      matchCategory: s.matchCategory || "",
      matchCostCenter: s.matchCostCenter || "",
    }));
  const defaultMode = entityMeta(def.entityType).defaultMode;
  return {
    ...def,
    name: def.name || entityMeta(def.entityType).title || def.entityType,
    active: def.active !== false,
    approvalMode: (def.approvalMode === "SEQUENTIAL" || def.approvalMode === "TIER" || def.approvalMode === "PARALLEL"
      ? def.approvalMode
      : defaultMode) as "SEQUENTIAL" | "TIER" | "PARALLEL" | "",
    autoApproveBelowAmount: def.autoApproveBelowAmount ?? undefined,
    remindAfterHours: def.remindAfterHours ?? undefined,
    escalateAfterHours: def.escalateAfterHours ?? undefined,
    escalateToRole: def.escalateToRole || "",
    steps: steps.length ? steps : [emptyStep(1, defaultRole)],
  };
}

function formatMoney(n: number) {
  return formatMoneyLib(n, null, { maximumFractionDigits: 0 });
}

/** Preview who acts at a sample amount for the configured mode. */
function previewApprover(
  amount: number,
  draft: WorkflowDefinitionDto
): {
  kind: "auto" | "role" | "chain" | "parallel" | "none";
  role?: string;
  stepLabel?: string;
  stepIndex?: number;
  chain?: string[];
} {
  if (draft.active === false) return { kind: "none" };
  const auto = Number(draft.autoApproveBelowAmount ?? NaN);
  if (!Number.isNaN(auto) && amount < auto) return { kind: "auto" };

  const steps = draft.steps || [];
  if (!steps.length) return { kind: "none" };

  const applicable = steps
    .map((s, i) => ({ s, i }))
    .filter(({ s }) => amount >= Number(s.triggerMinAmount ?? 0));

  if (draft.approvalMode === "SEQUENTIAL") {
    const chain = (applicable.length ? applicable : [{ s: steps[0], i: 0 }]).map(
      ({ s, i }) => s.approverRole || `Step ${i + 1}`
    );
    const first = applicable[0] || { s: steps[0], i: 0 };
    return {
      kind: "chain",
      role: first.s.approverRole,
      stepLabel: first.s.label || `Step ${first.i + 1}`,
      stepIndex: first.i,
      chain,
    };
  }

  if (draft.approvalMode === "PARALLEL") {
    const roles = (applicable.length ? applicable : [{ s: steps[0], i: 0 }]).map(
      ({ s, i }) => s.approverRole || `Step ${i + 1}`
    );
    return { kind: "parallel", chain: roles };
  }

  // TIER — highest matching threshold
  let stepIndex = 0;
  steps.forEach((s, i) => {
    if (amount >= Number(s.triggerMinAmount ?? 0)) stepIndex = i;
  });
  const match = steps[stepIndex];
  return {
    kind: "role",
    role: match.approverRole,
    stepLabel: match.label || `Step ${stepIndex + 1}`,
    stepIndex,
  };
}

export function WorkflowSettingsPanel() {
  const { toast } = useToast();
  const [loading, setLoading] = useState(true);
  const [savingKey, setSavingKey] = useState<string | null>(null);
  const [selectedType, setSelectedType] = useState("");
  const [newEntityType, setNewEntityType] = useState("");
  const [drafts, setDrafts] = useState<Record<string, WorkflowDefinitionDto>>({});
  const [baseline, setBaseline] = useState<Record<string, string>>({});
  const [simulateAmount, setSimulateAmount] = useState("25000");
  const [roleOptions, setRoleOptions] = useState<string[]>([]);

  const load = async () => {
    try {
      setLoading(true);
      const [defs, rbac] = await Promise.all([
        workflowApi.listDefinitions(),
        authApi.getTenantRolesRbac().catch(() => null),
      ]);
      const fromRbac = (rbac?.roles || []).map((r) => r.roleName).filter(Boolean);
      setRoleOptions(fromRbac);
      const next: Record<string, WorkflowDefinitionDto> = {};
      const nextBaseline: Record<string, string> = {};
      for (const definition of defs || []) {
        const normalized = normalizeDefinition(definition);
        next[definition.entityType] = normalized;
        nextBaseline[definition.entityType] = JSON.stringify(normalized);
      }
      setDrafts(next);
      setBaseline(nextBaseline);
      setSelectedType((prev) => (next[prev] ? prev : Object.keys(next)[0] || ""));
    } catch (err) {
      toast({
        title: "Failed to load workflows",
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

  const draft = drafts[selectedType];
  const meta = entityMeta(selectedType);
  const dirty = draft ? JSON.stringify(draft) !== baseline[selectedType] : false;
  const isSequential = draft?.approvalMode === "SEQUENTIAL";
  const isParallel = draft?.approvalMode === "PARALLEL";

  const simAmount = Number(simulateAmount) || 0;
  const preview = useMemo(
    () => (draft ? previewApprover(simAmount, draft) : { kind: "none" as const }),
    [draft, simAmount]
  );

  const updateDraft = (patch: Partial<WorkflowDefinitionDto>) => {
    setDrafts((prev) => ({
      ...prev,
      [selectedType]: { ...prev[selectedType], ...patch },
    }));
  };

  const updateStep = (index: number, patch: Partial<WorkflowStepDto>) => {
    const steps = [...(draft.steps || [])];
    steps[index] = { ...steps[index], ...patch };
    updateDraft({ steps });
  };

  const addStep = () => {
    const steps = [...(draft.steps || [])];
    steps.push(emptyStep(steps.length + 1, roleOptions[0] || ""));
    updateDraft({ steps });
  };

  const createWorkflow = () => {
    const entityType = newEntityType.trim().toUpperCase().replace(/\s+/g, "_");
    if (!entityType || drafts[entityType]) return;
    const draft: WorkflowDefinitionDto = {
      entityType,
      name: entityMeta(entityType).title,
      active: false,
      approvalMode: "",
      steps: [emptyStep(1)],
    };
    setDrafts((previous) => ({ ...previous, [entityType]: draft }));
    setBaseline((previous) => ({ ...previous, [entityType]: "" }));
    setSelectedType(entityType);
    setNewEntityType("");
  };

  const removeStep = (index: number) => {
    const steps = (draft.steps || [])
      .filter((_, i) => i !== index)
      .map((s, i) => ({ ...s, stepOrder: i + 1 }));
    updateDraft({ steps: steps.length ? steps : [emptyStep(1, roleOptions[0] || "")] });
  };

  const moveStep = (index: number, direction: -1 | 1) => {
    const steps = [...(draft.steps || [])];
    const target = index + direction;
    if (target < 0 || target >= steps.length) return;
    [steps[index], steps[target]] = [steps[target], steps[index]];
    updateDraft({ steps: steps.map((s, i) => ({ ...s, stepOrder: i + 1 })) });
  };

  const handleSave = async () => {
    if (!draft) return;
    try {
      setSavingKey(selectedType);
      const payload: WorkflowDefinitionDto = {
        ...draft,
        entityType: selectedType,
        approvalMode:
          draft.approvalMode === "SEQUENTIAL" || draft.approvalMode === "PARALLEL"
            ? draft.approvalMode
            : "TIER",
        steps: (draft.steps || []).map((s, i) => ({
          stepOrder: i + 1,
          approverRole: s.approverRole,
          triggerMinAmount: Number(s.triggerMinAmount ?? 0),
          label: s.label?.trim() || undefined,
          matchDepartment: s.matchDepartment?.trim() || undefined,
          matchCategory: s.matchCategory?.trim() || undefined,
          matchCostCenter: s.matchCostCenter?.trim() || undefined,
        })),
        autoApproveBelowAmount:
          draft.autoApproveBelowAmount === undefined ||
          draft.autoApproveBelowAmount === null ||
          Number.isNaN(Number(draft.autoApproveBelowAmount))
            ? undefined
            : Number(draft.autoApproveBelowAmount),
        remindAfterHours:
          draft.remindAfterHours === undefined ||
          draft.remindAfterHours === null ||
          Number.isNaN(Number(draft.remindAfterHours))
            ? undefined
            : Number(draft.remindAfterHours),
        escalateAfterHours:
          draft.escalateAfterHours === undefined ||
          draft.escalateAfterHours === null ||
          Number.isNaN(Number(draft.escalateAfterHours))
            ? undefined
            : Number(draft.escalateAfterHours),
        escalateToRole: draft.escalateToRole?.trim() || undefined,
      };
      await workflowApi.upsertDefinition(payload);
      toast({ title: "Workflow saved", description: `${meta.title} updated.` });
      await load();
    } catch (err) {
      toast({
        title: "Failed to save workflow",
        description: err instanceof Error ? err.message : "Please try again.",
        variant: "destructive",
      });
    } finally {
      setSavingKey(null);
    }
  };

  if (loading) {
    return (
      <div className="flex h-72 items-center justify-center rounded-lg border border-border bg-card">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    );
  }

  if (!draft) {
    return (
      <div className="rounded-lg border border-dashed border-border bg-card p-8 text-center">
        <h2 className="text-sm font-semibold text-foreground">No workflows configured</h2>
        <p className="mx-auto mt-2 max-w-lg text-xs text-muted-foreground">
          Workflows are created by your organisation. Nothing is pre-seeded or assumed.
        </p>
        <div className="mx-auto mt-5 flex max-w-md gap-2">
          <Input value={newEntityType} onChange={(event) => setNewEntityType(event.target.value)}
            placeholder="Business document type, e.g. TENDER_AWARD" className="h-9 text-xs" />
          <Button type="button" size="sm" onClick={createWorkflow} disabled={!newEntityType.trim()}>
            <Plus className="mr-1 h-3.5 w-3.5" /> Create
          </Button>
        </div>
      </div>
    );
  }

  const Icon = meta.icon;
  const selectRoles = Array.from(
    new Set([...roleOptions, ...(draft.steps || []).map((s) => s.approverRole || "").filter(Boolean)])
  );

  return (
    <div className="overflow-hidden rounded-lg border border-border bg-card">
      <div className="border-b border-border bg-gradient-to-r from-secondary/80 to-card px-5 py-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold text-foreground">Approval Workflows</h2>
            <p className="mt-1 max-w-xl text-xs text-muted-foreground">
              Choose sequential (multi-step) or tier (single approver), then define steps and thresholds.
            </p>
          </div>
          {dirty && (
            <Badge variant="warning" className="animate-pulse text-[10px]">
              Unsaved changes
            </Badge>
          )}
        </div>
      </div>

      <div className="flex gap-2 overflow-x-auto border-b border-border px-4 py-3">
        {Object.keys(drafts).map((type) => {
          const selected = type === selectedType;
          const d = drafts[type];
          const typeMeta = entityMeta(type);
          const TypeIcon = typeMeta.icon;
          return (
            <button
              key={type}
              type="button"
              onClick={() => setSelectedType(type)}
              className={cn(
                "flex min-w-[160px] flex-shrink-0 items-center gap-3 rounded-lg border px-3 py-2.5 text-left transition-all",
                selected
                  ? "border-primary/40 bg-primary/5 shadow-sm ring-1 ring-primary/20"
                  : "border-border bg-background hover:border-primary/30 hover:bg-muted/40"
              )}
            >
              <span
                className={cn(
                  "flex h-9 w-9 items-center justify-center rounded-full",
                  selected ? "bg-primary text-primary-foreground" : "bg-muted text-muted-foreground"
                )}
              >
                <TypeIcon className="h-4 w-4" />
              </span>
              <span className="min-w-0">
                <span className="block text-xs font-semibold text-foreground">
                  {typeMeta.title}
                </span>
                <span className="mt-0.5 flex items-center gap-1.5 text-[10px] text-muted-foreground">
                  {d?.approvalMode === "SEQUENTIAL"
                    ? "Sequential"
                    : d?.approvalMode === "PARALLEL"
                      ? "Parallel"
                      : "Tier"} ·{" "}
                  {(d?.steps || []).length} step{(d?.steps || []).length === 1 ? "" : "s"}
                </span>
              </span>
            </button>
          );
        })}
        <div className="flex min-w-[230px] items-center gap-2 rounded-lg border border-dashed border-border px-2">
          <Input value={newEntityType} onChange={(event) => setNewEntityType(event.target.value)}
            placeholder="New document type" className="h-8 border-0 bg-transparent text-xs shadow-none" />
          <Button type="button" size="sm" variant="ghost" className="h-8 px-2 text-xs"
            onClick={createWorkflow} disabled={!newEntityType.trim()}>
            <Plus className="mr-1 h-3.5 w-3.5" /> Add
          </Button>
        </div>
      </div>

      <div className="grid gap-0 lg:grid-cols-[1fr_280px]">
        <div className="space-y-5 border-b border-border p-5 lg:border-b-0 lg:border-r">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 items-center justify-center rounded-full bg-primary/10 text-primary">
                <Icon className="h-4 w-4" />
              </div>
              <div>
                <h3 className="text-base font-semibold text-foreground">{meta.title}</h3>
                <p className="mt-0.5 max-w-lg text-xs text-muted-foreground">{meta.description}</p>
              </div>
            </div>
            <div className="flex items-center gap-2 rounded-full border border-border bg-muted/30 px-3 py-1.5">
              <span className="text-[11px] text-muted-foreground">Active</span>
              <Switch
                checked={draft.active !== false}
                onCheckedChange={(checked) => updateDraft({ active: checked })}
              />
            </div>
          </div>

          <div className="space-y-2">
            <Label className="text-xs">Approval mode</Label>
            <div className="grid gap-2 sm:grid-cols-3">
              <button
                type="button"
                onClick={() => updateDraft({ approvalMode: "SEQUENTIAL" })}
                className={cn(
                  "rounded-lg border p-3 text-left transition-all",
                  isSequential
                    ? "border-primary/40 bg-primary/5 ring-1 ring-primary/20"
                    : "border-border hover:border-primary/30"
                )}
              >
                <p className="text-xs font-semibold text-foreground">Sequential chain</p>
                <p className="mt-1 text-[10px] text-muted-foreground">
                  Each applicable step must approve in order (Manager → Director → …).
                </p>
              </button>
              <button
                type="button"
                onClick={() => updateDraft({ approvalMode: "TIER" })}
                className={cn(
                  "rounded-lg border p-3 text-left transition-all",
                  !isSequential && !isParallel
                    ? "border-primary/40 bg-primary/5 ring-1 ring-primary/20"
                    : "border-border hover:border-primary/30"
                )}
              >
                <p className="text-xs font-semibold text-foreground">Single tier</p>
                <p className="mt-1 text-[10px] text-muted-foreground">
                  Only the highest matching amount step must approve once.
                </p>
              </button>
              <button
                type="button"
                onClick={() => updateDraft({ approvalMode: "PARALLEL" })}
                className={cn(
                  "rounded-lg border p-3 text-left transition-all",
                  isParallel
                    ? "border-primary/40 bg-primary/5 ring-1 ring-primary/20"
                    : "border-border hover:border-primary/30"
                )}
              >
                <p className="text-xs font-semibold text-foreground">Parallel</p>
                <p className="mt-1 text-[10px] text-muted-foreground">
                  All applicable steps must approve — any order, any role may act any time.
                </p>
              </button>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label className="text-xs">Display name</Label>
              <Input
                value={draft.name || ""}
                onChange={(e) => updateDraft({ name: e.target.value })}
                className="h-9 border-border text-xs"
              />
            </div>
            <div className="space-y-1.5">
              <Label className="text-xs">Auto-approve below</Label>
              <Input
                type="number"
                min={0}
                step="0.01"
                value={draft.autoApproveBelowAmount ?? ""}
                onChange={(e) =>
                  updateDraft({
                    autoApproveBelowAmount:
                      e.target.value === "" ? undefined : Number(e.target.value),
                  })
                }
                placeholder="Optional"
                className="h-9 border-border text-xs"
              />
              <p className="text-[10px] text-muted-foreground">{meta.amountHint}</p>
            </div>
          </div>

          <div className="space-y-2 rounded-lg border border-dashed border-border p-3">
            <div className="flex items-center gap-2">
              <BellRing className="h-3.5 w-3.5 text-muted-foreground" />
              <p className="text-xs font-medium text-foreground">SLA reminders &amp; escalation</p>
            </div>
            <p className="text-[10px] text-muted-foreground">
              Optional — nudge and then escalate approvals that sit pending too long. Leave blank to disable.
            </p>
            <div className="grid gap-3 sm:grid-cols-3">
              <div className="space-y-1.5">
                <Label className="text-[11px]">Remind after (hours)</Label>
                <Input
                  type="number"
                  min={0}
                  step="1"
                  value={draft.remindAfterHours ?? ""}
                  onChange={(e) =>
                    updateDraft({
                      remindAfterHours: e.target.value === "" ? undefined : Number(e.target.value),
                    })
                  }
                  placeholder="Off"
                  className="h-9 border-border text-xs"
                />
              </div>
              <div className="space-y-1.5">
                <Label className="text-[11px]">Escalate after (hours)</Label>
                <Input
                  type="number"
                  min={0}
                  step="1"
                  value={draft.escalateAfterHours ?? ""}
                  onChange={(e) =>
                    updateDraft({
                      escalateAfterHours: e.target.value === "" ? undefined : Number(e.target.value),
                    })
                  }
                  placeholder="Off"
                  className="h-9 border-border text-xs"
                />
              </div>
              <div className="space-y-1.5">
                <Label className="text-[11px]">Escalate to role</Label>
                <Select
                  value={draft.escalateToRole || "__none"}
                  onValueChange={(value) => updateDraft({ escalateToRole: value === "__none" ? "" : value })}
                >
                  <SelectTrigger className="h-9 border-border text-xs">
                    <SelectValue placeholder="None" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="__none" className="text-xs">None</SelectItem>
                    {roleOptions.map((role) => (
                      <SelectItem key={role} value={role} className="text-xs">
                        {role}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between gap-2">
              <div>
                <p className="text-sm font-medium text-foreground">Approval steps</p>
                <p className="text-[11px] text-muted-foreground">
                  {isSequential
                    ? "Order matters. Steps whose min amount is met must approve in sequence."
                    : isParallel
                      ? "Order doesn't matter. Every applicable step's role must approve before completion."
                      : "The highest min-amount step the document meets is the sole approver."}
                </p>
              </div>
              <Button type="button" size="sm" variant="outline" className="h-9 text-xs" onClick={addStep}>
                <Plus className="mr-1.5 h-3.5 w-3.5" />
                Add step
              </Button>
            </div>

            <div className="relative space-y-0 pl-2">
              {(draft.steps || []).map((step, index) => {
                const isLast = index === (draft.steps || []).length - 1;
                const activeInPreview =
                  (preview.kind === "role" || preview.kind === "chain") &&
                  preview.stepIndex === index;
                const inChain =
                  (preview.kind === "chain" && isSequential) ||
                  (preview.kind === "parallel" && isParallel);
                const highlightStep = (inChain || activeInPreview) && amountMeetsStep(simAmount, step);
                return (
                  <div key={`${selectedType}-step-${index}`} className="relative flex gap-3 pb-4">
                    <div className="relative flex w-8 flex-col items-center">
                      <div
                        className={cn(
                          "z-10 flex h-8 w-8 items-center justify-center rounded-full text-xs font-semibold transition-colors",
                          highlightStep
                            ? "bg-primary text-primary-foreground ring-4 ring-primary/20"
                            : "bg-muted text-muted-foreground"
                        )}
                      >
                        {index + 1}
                      </div>
                      {!isLast && <div className="absolute top-8 bottom-0 w-px bg-border" />}
                    </div>

                    <div
                      className={cn(
                        "min-w-0 flex-1 rounded-lg border p-3 transition-all",
                        highlightStep
                          ? "border-primary/40 bg-primary/5 shadow-sm"
                          : "border-border bg-background hover:border-primary/25"
                      )}
                    >
                      <div className="mb-3 flex items-center justify-between gap-2">
                        <p className="text-xs font-medium text-foreground">
                          {step.label?.trim() || `Step ${index + 1}`}
                        </p>
                        <div className="flex items-center gap-0.5">
                          <Button
                            type="button"
                            size="sm"
                            variant="ghost"
                            className="h-7 w-7 p-0"
                            onClick={() => moveStep(index, -1)}
                            disabled={index === 0}
                            aria-label="Move up"
                          >
                            <ArrowUp className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            type="button"
                            size="sm"
                            variant="ghost"
                            className="h-7 w-7 p-0"
                            onClick={() => moveStep(index, 1)}
                            disabled={isLast}
                            aria-label="Move down"
                          >
                            <ArrowDown className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            type="button"
                            size="sm"
                            variant="ghost"
                            className="h-7 w-7 p-0 text-destructive hover:text-destructive"
                            onClick={() => removeStep(index)}
                            aria-label="Remove"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        </div>
                      </div>

                      <div className="grid gap-3 sm:grid-cols-3">
                        <div className="space-y-1.5">
                          <Label className="text-[11px]">Approver role</Label>
                          <Select
                            value={step.approverRole || "MANAGER"}
                            onValueChange={(value) => updateStep(index, { approverRole: value })}
                          >
                            <SelectTrigger className="h-9 border-border text-xs">
                              <SelectValue />
                            </SelectTrigger>
                            <SelectContent>
                              {selectRoles.map((role) => (
                                <SelectItem key={role} value={role} className="text-xs">
                                  {role}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                        </div>
                        <div className="space-y-1.5">
                          <Label className="text-[11px]">Min amount</Label>
                          <Input
                            type="number"
                            min={0}
                            step="0.01"
                            value={step.triggerMinAmount ?? 0}
                            onChange={(e) =>
                              updateStep(index, {
                                triggerMinAmount:
                                  e.target.value === "" ? 0 : Number(e.target.value),
                              })
                            }
                            className="h-9 border-border text-xs"
                          />
                        </div>
                        <div className="space-y-1.5">
                          <Label className="text-[11px]">Label</Label>
                          <Input
                            value={step.label || ""}
                            onChange={(e) => updateStep(index, { label: e.target.value })}
                            placeholder="e.g. Director (≥ $50k)"
                            className="h-9 border-border text-xs"
                          />
                        </div>
                      </div>

                      <div className="mt-3 space-y-1.5">
                        <Label className="text-[11px] text-muted-foreground">
                          Only applies when (optional — blank matches any)
                        </Label>
                        <div className="grid gap-3 sm:grid-cols-3">
                          <div className="space-y-1.5">
                            <Label className="text-[11px]">Department</Label>
                            <Input
                              value={step.matchDepartment || ""}
                              onChange={(e) => updateStep(index, { matchDepartment: e.target.value })}
                              placeholder="Any department"
                              className="h-9 border-border text-xs"
                            />
                          </div>
                          <div className="space-y-1.5">
                            <Label className="text-[11px]">Category</Label>
                            <Input
                              value={step.matchCategory || ""}
                              onChange={(e) => updateStep(index, { matchCategory: e.target.value })}
                              placeholder="Any category"
                              className="h-9 border-border text-xs"
                            />
                          </div>
                          <div className="space-y-1.5">
                            <Label className="text-[11px]">Cost center</Label>
                            <Input
                              value={step.matchCostCenter || ""}
                              onChange={(e) => updateStep(index, { matchCostCenter: e.target.value })}
                              placeholder="Any cost center"
                              className="h-9 border-border text-xs"
                            />
                          </div>
                        </div>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>

        <aside className="space-y-4 bg-muted/20 p-5">
          <div className="rounded-lg border border-border bg-card p-4 shadow-sm">
            <div className="mb-3 flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-primary" />
              <p className="text-xs font-semibold text-foreground">Try an amount</p>
            </div>
            <Label className="text-[11px]">Sample amount</Label>
            <Input
              type="number"
              min={0}
              value={simulateAmount}
              onChange={(e) => setSimulateAmount(e.target.value)}
              className="mt-1.5 h-9 border-border text-xs"
            />
            <div className="mt-2 flex flex-wrap gap-1.5">
              {[1000, 10000, 25000, 75000].map((n) => (
                <button
                  key={n}
                  type="button"
                  onClick={() => setSimulateAmount(String(n))}
                  className={cn(
                    "rounded-full border px-2.5 py-1 text-[10px] transition-colors",
                    Number(simulateAmount) === n
                      ? "border-primary bg-primary/10 text-primary"
                      : "border-border text-muted-foreground hover:border-primary/40"
                  )}
                >
                  {formatMoney(n)}
                </button>
              ))}
            </div>

            <div className="mt-4 rounded-md border border-dashed border-border bg-muted/30 p-3">
              <p className="text-[10px] uppercase tracking-wide text-muted-foreground">
                At {formatMoney(simAmount)}
              </p>
              {preview.kind === "auto" && (
                <p className="mt-1 text-sm font-semibold text-emerald-700">Auto-approved</p>
              )}
              {preview.kind === "chain" && (
                <>
                  <p className="mt-1 text-sm font-semibold text-foreground">
                    Chain: {(preview.chain || []).join(" → ")}
                  </p>
                  <p className="mt-0.5 text-[11px] text-muted-foreground">
                    Starts with {preview.role}
                    {preview.stepLabel ? ` · ${preview.stepLabel}` : ""}
                  </p>
                </>
              )}
              {preview.kind === "role" && (
                <>
                  <p className="mt-1 text-sm font-semibold text-foreground">
                    Needs {preview.role}
                  </p>
                  {preview.stepLabel && (
                    <p className="mt-0.5 text-[11px] text-muted-foreground">{preview.stepLabel}</p>
                  )}
                </>
              )}
              {preview.kind === "parallel" && (
                <>
                  <p className="mt-1 text-sm font-semibold text-foreground">
                    Needs all: {(preview.chain || []).join(", ")}
                  </p>
                  <p className="mt-0.5 text-[11px] text-muted-foreground">
                    Any order — approval completes once every role above has approved.
                  </p>
                </>
              )}
              {preview.kind === "none" && (
                <p className="mt-1 text-sm font-semibold text-amber-700">Workflow inactive</p>
              )}
            </div>
          </div>

          <div className="rounded-lg border border-border bg-card p-4 text-[11px] leading-relaxed text-muted-foreground">
            <p className="font-medium text-foreground">How it works</p>
            <ul className="mt-2 list-disc space-y-1.5 pl-4">
              <li>Auto-approve runs first when a threshold is set.</li>
              <li>
                {isSequential
                  ? "Sequential: every applicable step must approve, in order, before the document is fully approved."
                  : isParallel
                    ? "Parallel: every applicable step's role must approve, in any order, before the document is fully approved."
                    : "Tier: only the highest matching amount step must approve once."}
              </li>
              <li>Approver roles should also hold the matching approve permission.</li>
              <li>Switch mode anytime — save to apply for new approvals.</li>
            </ul>
          </div>
        </aside>
      </div>

      <div
        className={cn(
          "sticky bottom-0 flex flex-wrap items-center justify-between gap-3 border-t border-border px-5 py-3",
          dirty ? "bg-amber-50/90 backdrop-blur" : "bg-card"
        )}
      >
        <p className="text-xs text-muted-foreground">
          {dirty
            ? "Unsaved workflow changes — preview updates live as you edit."
            : "Workflow matches what is saved on the server."}
        </p>
        <Button
          type="button"
          size="sm"
          className="h-9 text-xs"
          onClick={handleSave}
          disabled={savingKey === selectedType || !dirty}
        >
          {savingKey === selectedType ? (
            <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />
          ) : (
            <Save className="mr-1.5 h-3.5 w-3.5" />
          )}
          Save {meta.title}
        </Button>
      </div>
    </div>
  );
}

function amountMeetsStep(amount: number, step: WorkflowStepDto) {
  return amount >= Number(step.triggerMinAmount ?? 0);
}
