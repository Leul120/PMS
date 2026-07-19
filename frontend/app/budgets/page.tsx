"use client";

import { useState, useEffect, useCallback } from "react";
import { DashboardLayout } from "@/components/dashboard-layout";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import { Progress } from "@/components/ui/progress";
import { RequireAccess } from "@/components/require-role";
import { useAuthStore } from "@/lib/auth-store";
import { useToast } from "@/hooks/use-toast";
import { budgetApi, type BudgetDto } from "@/lib/api";
import { Loader2, Plus, Search, FilePieChart } from "lucide-react";

function emptyForm() {
  return {
    name: "",
    department: "",
    costCenter: "",
    periodStart: "",
    periodEnd: "",
    amount: "",
    currency: "USD",
    active: true,
  };
}

function formatMoney(n: number | undefined, currency = "USD") {
  return `${currency} ${Number(n || 0).toLocaleString(undefined, { maximumFractionDigits: 2 })}`;
}

function UtilizationBar({ budget }: { budget: BudgetDto }) {
  const used = Number(budget.reservedAmount || 0) + Number(budget.committedAmount || 0);
  const pct = budget.amount > 0 ? Math.min(100, (used / budget.amount) * 100) : 0;
  const over = used > budget.amount;
  return (
    <div className="min-w-[120px]">
      <Progress
        value={pct}
        className={`h-1.5 ${over ? "[&>div]:bg-red-500" : pct > 85 ? "[&>div]:bg-amber-500" : "[&>div]:bg-emerald-500"}`}
      />
      <p className="text-[10px] text-gray-400 mt-1">{pct.toFixed(0)}% used</p>
    </div>
  );
}

export default function BudgetsPage() {
  const [budgets, setBudgets] = useState<BudgetDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState("");
  const [showInactive, setShowInactive] = useState(false);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<BudgetDto | null>(null);
  const [formData, setFormData] = useState(emptyForm());
  const [saving, setSaving] = useState(false);
  const { toast } = useToast();
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const canManage = hasPermission("budgets:manage");

  const loadBudgets = useCallback(async () => {
    try {
      setLoading(true);
      const data = await budgetApi.list(!showInactive);
      setBudgets(data || []);
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to load budgets",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  }, [showInactive, toast]);

  useEffect(() => {
    loadBudgets();
  }, [loadBudgets]);

  const filtered = budgets.filter((b) => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return true;
    return (
      b.name?.toLowerCase().includes(q) ||
      b.department?.toLowerCase().includes(q) ||
      b.costCenter?.toLowerCase().includes(q)
    );
  });

  const totalAmount = budgets.reduce((s, b) => s + Number(b.amount || 0), 0);
  const totalAvailable = budgets.reduce((s, b) => s + Number(b.availableAmount || 0), 0);
  const totalCommitted = budgets.reduce((s, b) => s + Number(b.committedAmount || 0), 0);

  function openCreate() {
    setEditing(null);
    setFormData(emptyForm());
    setDialogOpen(true);
  }

  function openEdit(b: BudgetDto) {
    setEditing(b);
    setFormData({
      name: b.name || "",
      department: b.department || "",
      costCenter: b.costCenter || "",
      periodStart: b.periodStart || "",
      periodEnd: b.periodEnd || "",
      amount: String(b.amount ?? ""),
      currency: b.currency || "USD",
      active: b.active !== false,
    });
    setDialogOpen(true);
  }

  async function handleSave(e: React.FormEvent) {
    e.preventDefault();
    try {
      setSaving(true);
      const payload = {
        name: formData.name,
        department: formData.department || undefined,
        costCenter: formData.costCenter || undefined,
        periodStart: formData.periodStart,
        periodEnd: formData.periodEnd,
        amount: parseFloat(formData.amount),
        currency: formData.currency || undefined,
        active: formData.active,
      };
      if (editing) {
        await budgetApi.update(editing.id, payload);
        toast({ title: "Budget updated" });
      } else {
        await budgetApi.create(payload);
        toast({ title: "Budget created" });
      }
      setDialogOpen(false);
      setFormData(emptyForm());
      setEditing(null);
      loadBudgets();
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to save budget",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  return (
    <RequireAccess permission="budgets:read" anyOf={["budgets:manage"]}>
      <DashboardLayout>
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h1 className="text-xl font-semibold text-gray-900">Budgets</h1>
              <p className="text-xs text-gray-500 mt-0.5">
                Department and cost-center budgets that reserve funds against requisitions and POs
              </p>
            </div>
            {canManage && (
              <Button size="sm" className="text-xs h-8 gap-1.5" onClick={openCreate}>
                <Plus className="h-3.5 w-3.5" /> New Budget
              </Button>
            )}
          </div>

          <div className="grid grid-cols-3 divide-x divide-gray-200 border border-gray-200 rounded">
            <div className="px-4 py-3">
              <p className="text-[10px] font-medium text-gray-400 uppercase tracking-wide">Total Budgeted</p>
              {loading ? <div className="h-5 w-20 bg-gray-100 rounded animate-pulse mt-1" /> : (
                <p className="text-lg font-semibold text-gray-900 mt-0.5">{formatMoney(totalAmount)}</p>
              )}
            </div>
            <div className="px-4 py-3">
              <p className="text-[10px] font-medium text-gray-400 uppercase tracking-wide">Committed</p>
              {loading ? <div className="h-5 w-20 bg-gray-100 rounded animate-pulse mt-1" /> : (
                <p className="text-lg font-semibold text-gray-900 mt-0.5">{formatMoney(totalCommitted)}</p>
              )}
            </div>
            <div className="px-4 py-3">
              <p className="text-[10px] font-medium text-gray-400 uppercase tracking-wide">Available</p>
              {loading ? <div className="h-5 w-20 bg-gray-100 rounded animate-pulse mt-1" /> : (
                <p className="text-lg font-semibold text-emerald-700 mt-0.5">{formatMoney(totalAvailable)}</p>
              )}
            </div>
          </div>

          <div className="border border-gray-200 rounded overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3 border-b border-gray-100">
              <p className="text-sm font-medium text-gray-700">All Budgets</p>
              <div className="flex gap-2">
                <div className="relative">
                  <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-400" />
                  <Input
                    type="search"
                    placeholder="Search budgets..."
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    className="pl-8 w-[200px] h-8 text-xs border-gray-200"
                  />
                </div>
                <Button
                  variant="outline"
                  size="sm"
                  className="h-8 text-xs"
                  onClick={() => setShowInactive((v) => !v)}
                >
                  {showInactive ? "Showing all" : "Active only"}
                </Button>
              </div>
            </div>
            <Table>
              <TableHeader>
                <TableRow className="hover:bg-transparent">
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Budget</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Department / Cost Center</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Period</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Amount</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Available</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Utilization</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Status</TableHead>
                  {canManage && (
                    <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2 text-right">Actions</TableHead>
                  )}
                </TableRow>
              </TableHeader>
              <TableBody>
                {loading ? (
                  <TableRow><TableCell colSpan={8} className="text-center py-12">
                    <Loader2 className="h-5 w-5 animate-spin mx-auto text-gray-400" />
                  </TableCell></TableRow>
                ) : filtered.length === 0 ? (
                  <TableRow><TableCell colSpan={8} className="text-center py-12">
                    <FilePieChart className="h-6 w-6 text-gray-300 mx-auto mb-2" />
                    <p className="text-xs font-medium text-gray-500">No budgets found.</p>
                    <p className="text-[10px] text-gray-400 mt-0.5">
                      Create a budget to track spend against a department or cost center.
                    </p>
                  </TableCell></TableRow>
                ) : filtered.map((b) => (
                  <TableRow key={b.id} className="hover:bg-gray-50 transition-colors">
                    <TableCell className="py-2.5">
                      <p className="text-xs font-medium">{b.name}</p>
                    </TableCell>
                    <TableCell className="text-xs text-gray-600 py-2.5">
                      {b.department || "—"}{b.costCenter ? ` · ${b.costCenter}` : ""}
                    </TableCell>
                    <TableCell className="text-[10px] text-gray-500 py-2.5">
                      {b.periodStart ? new Date(b.periodStart).toLocaleDateString() : "—"}
                      {" – "}
                      {b.periodEnd ? new Date(b.periodEnd).toLocaleDateString() : "—"}
                    </TableCell>
                    <TableCell className="text-xs font-semibold text-gray-900 py-2.5">
                      {formatMoney(b.amount, b.currency)}
                    </TableCell>
                    <TableCell className="text-xs text-gray-600 py-2.5">
                      {formatMoney(b.availableAmount, b.currency)}
                    </TableCell>
                    <TableCell className="py-2.5"><UtilizationBar budget={b} /></TableCell>
                    <TableCell className="py-2.5">
                      <span className={`inline-flex px-1.5 py-0.5 rounded text-[10px] font-medium ${b.active ? "bg-emerald-100 text-emerald-700" : "bg-gray-100 text-gray-600"}`}>
                        {b.active ? "Active" : "Inactive"}
                      </span>
                    </TableCell>
                    {canManage && (
                      <TableCell className="py-2.5 text-right">
                        <Button variant="ghost" size="sm" className="h-7 text-[11px]" onClick={() => openEdit(b)}>
                          Edit
                        </Button>
                      </TableCell>
                    )}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </div>

        <Dialog open={dialogOpen} onOpenChange={setDialogOpen}>
          <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto rounded">
            <DialogHeader>
              <DialogTitle className="text-sm font-semibold">{editing ? "Edit Budget" : "New Budget"}</DialogTitle>
              <DialogDescription className="text-xs">
                Budgets reserve funds when requisitions and POs are created against a matching department or cost center.
              </DialogDescription>
            </DialogHeader>
            <form onSubmit={handleSave} className="space-y-3">
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Name *</Label>
                <Input
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                  placeholder="e.g. FY26 Engineering Budget"
                  required
                  className="h-8 text-xs border-gray-200"
                />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Department</Label>
                  <Input
                    value={formData.department}
                    onChange={(e) => setFormData({ ...formData, department: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Cost Center</Label>
                  <Input
                    value={formData.costCenter}
                    onChange={(e) => setFormData({ ...formData, costCenter: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Period Start *</Label>
                  <Input
                    type="date"
                    value={formData.periodStart}
                    onChange={(e) => setFormData({ ...formData, periodStart: e.target.value })}
                    required
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Period End *</Label>
                  <Input
                    type="date"
                    value={formData.periodEnd}
                    onChange={(e) => setFormData({ ...formData, periodEnd: e.target.value })}
                    required
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Amount *</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={formData.amount}
                    onChange={(e) => setFormData({ ...formData, amount: e.target.value })}
                    placeholder="0.00"
                    required
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Currency</Label>
                  <Input
                    value={formData.currency}
                    onChange={(e) => setFormData({ ...formData, currency: e.target.value.toUpperCase() })}
                    placeholder="USD"
                    maxLength={3}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              {editing && (
                <div className="flex items-center gap-2">
                  <input
                    type="checkbox"
                    id="budget-active"
                    checked={formData.active}
                    onChange={(e) => setFormData({ ...formData, active: e.target.checked })}
                    className="h-3.5 w-3.5"
                  />
                  <Label htmlFor="budget-active" className="text-xs font-medium">Active</Label>
                </div>
              )}
              <DialogFooter className="gap-2 sm:gap-0 pt-1">
                <Button type="button" variant="outline" size="sm" className="h-8 text-xs" onClick={() => setDialogOpen(false)}>
                  Cancel
                </Button>
                <Button type="submit" size="sm" className="h-8 text-xs" disabled={saving}>
                  {saving && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                  {editing ? "Save Changes" : "Create Budget"}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>
      </DashboardLayout>
    </RequireAccess>
  );
}
