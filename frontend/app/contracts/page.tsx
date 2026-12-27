"use client";

import { useState, useEffect, useCallback } from "react";
import { DashboardLayout } from "@/components/dashboard-layout";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import {
  Select, SelectContent, SelectItem, SelectTrigger, SelectValue,
} from "@/components/ui/select";
import {
  DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel,
  DropdownMenuSeparator, DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { RequireAccess } from "@/components/require-role";
import { useAuthStore } from "@/lib/auth-store";
import { useToast } from "@/hooks/use-toast";
import { formatMoney, getOrgFormatSettings } from "@/lib/format";
import { StatusChip } from "@/components/status-chip";
import {
  contractApi, vendorApi,
  type ContractAmendmentDto, type ContractDto,
} from "@/lib/api";
import {
  FileSignature, Loader2, MoreHorizontal, Plus, Search, XCircle,
} from "lucide-react";


type LineForm = {
  id?: number;
  itemCode: string;
  itemName: string;
  quantity: string;
  unitPrice: string;
  baselineUnitPrice: string;
  unit: string;
};


function emptyLine(): LineForm {
  return { itemCode: "", itemName: "", quantity: "1", unitPrice: "", baselineUnitPrice: "", unit: "EA" };
}

function emptyForm() {
  return {
    title: "",
    vendorId: "",
    contractNumber: "",
    startDate: "",
    endDate: "",
    totalValue: "",
    currency: getOrgFormatSettings().currency || "USD",
    costCenter: "",
    glAccount: "",
    notes: "",
    lines: [emptyLine()] as LineForm[],
  };
}

function money(currency: string | undefined, n: number | undefined) {
  return formatMoney(n, currency);
}

export default function ContractsPage() {
  const [contracts, setContracts] = useState<ContractDto[]>([]);
  const [vendors, setVendors] = useState<Array<{ id: string; name: string }>>([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [dialogOpen, setDialogOpen] = useState(false);
  const [formData, setFormData] = useState(emptyForm());
  const [saving, setSaving] = useState(false);
  const [actionId, setActionId] = useState<number | null>(null);
  const [detail, setDetail] = useState<ContractDto | null>(null);
  const [amendments, setAmendments] = useState<ContractAmendmentDto[]>([]);
  const [amendOpen, setAmendOpen] = useState(false);
  const [amendTarget, setAmendTarget] = useState<ContractDto | null>(null);
  const [amendReason, setAmendReason] = useState("");
  const [amendForm, setAmendForm] = useState(emptyForm());
  const { toast } = useToast();
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const canManage = hasPermission("contracts:manage");

  const loadContracts = useCallback(async () => {
    try {
      setLoading(true);
      const data = await contractApi.list(statusFilter === "ALL" ? undefined : statusFilter);
      setContracts(data || []);
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to load contracts",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  }, [statusFilter, toast]);

  useEffect(() => {
    loadContracts();
  }, [loadContracts]);

  useEffect(() => {
    vendorApi.getAllList()
      .then((list: any[]) =>
        setVendors(
          (list || []).map((v) => ({
            id: String(v.vendorId || v.id),
            name: v.companyName || v.name || `Vendor #${v.vendorId || v.id}`,
          }))
        )
      )
      .catch(() => setVendors([]));
  }, []);

  const filtered = contracts.filter((c) => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return true;
    return (
      c.contractNumber?.toLowerCase().includes(q) ||
      c.title?.toLowerCase().includes(q) ||
      c.vendorName?.toLowerCase().includes(q)
    );
  });

  function parseLines(lines: LineForm[]) {
    return lines
      .filter((l) => l.itemName.trim() && l.unitPrice && Number(l.quantity) > 0)
      .map((l) => ({
        id: l.id,
        itemCode: l.itemCode.trim() || undefined,
        itemName: l.itemName.trim(),
        quantity: parseInt(l.quantity, 10) || 1,
        unitPrice: parseFloat(l.unitPrice),
        baselineUnitPrice: l.baselineUnitPrice ? parseFloat(l.baselineUnitPrice) : undefined,
        unit: l.unit || "EA",
      }));
  }

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    if (!formData.vendorId) {
      toast({ title: "Vendor required", description: "Select a vendor for this contract.", variant: "destructive" });
      return;
    }
    const lines = parseLines(formData.lines);
    if (lines.length === 0 && !formData.totalValue) {
      toast({
        title: "Value required",
        description: "Add catalog lines or enter a total value.",
        variant: "destructive",
      });
      return;
    }
    try {
      setSaving(true);
      await contractApi.create({
        title: formData.title,
        vendorId: Number(formData.vendorId),
        contractNumber: formData.contractNumber || undefined,
        startDate: formData.startDate || undefined,
        endDate: formData.endDate || undefined,
        totalValue: lines.length === 0 ? parseFloat(formData.totalValue) : undefined,
        currency: formData.currency || undefined,
        costCenter: formData.costCenter || undefined,
        glAccount: formData.glAccount || undefined,
        notes: formData.notes || undefined,
        lines: lines.length > 0 ? lines : undefined,
      });
      toast({ title: "Contract created", description: "Activate it once ready to release purchase orders." });
      setDialogOpen(false);
      setFormData(emptyForm());
      loadContracts();
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to create contract",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  async function openDetail(c: ContractDto) {
    try {
      const full = await contractApi.get(c.id);
      setDetail(full);
      const hist = await contractApi.listAmendments(c.id).catch(() => []);
      setAmendments(Array.isArray(hist) ? hist : []);
    } catch {
      setDetail(c);
      setAmendments([]);
    }
  }

  async function openAmend(c: ContractDto) {
    let source = c;
    try {
      source = await contractApi.get(c.id);
    } catch { /* use list row */ }
    setAmendTarget(source);
    setAmendReason("");
    setAmendForm({
      ...emptyForm(),
      title: source.title || "",
      vendorId: String(source.vendorId),
      startDate: source.startDate ? String(source.startDate).slice(0, 10) : "",
      endDate: source.endDate ? String(source.endDate).slice(0, 10) : "",
      totalValue: String(source.totalValue ?? ""),
      currency: source.currency || "USD",
      costCenter: source.costCenter || "",
      glAccount: source.glAccount || "",
      notes: source.notes || "",
      lines: (source.lines?.length
        ? source.lines.map((l) => ({
            id: l.id,
            itemCode: l.itemCode || "",
            itemName: l.itemName || "",
            quantity: String(l.quantity ?? 1),
            unitPrice: String(l.unitPrice ?? ""),
            baselineUnitPrice: l.baselineUnitPrice != null ? String(l.baselineUnitPrice) : "",
            unit: l.unit || "EA",
          }))
        : [emptyLine()]),
    });
    setAmendOpen(true);
  }

  async function handleAmend(e: React.FormEvent) {
    e.preventDefault();
    if (!amendTarget) return;
    if (!amendReason.trim()) {
      toast({ title: "Reason required", description: "Describe why this amendment is needed.", variant: "destructive" });
      return;
    }
    const lines = parseLines(amendForm.lines);
    try {
      setSaving(true);
      await contractApi.amend(amendTarget.id, {
        reason: amendReason.trim(),
        title: amendForm.title || undefined,
        startDate: amendForm.startDate || undefined,
        endDate: amendForm.endDate || undefined,
        totalValue: lines.length === 0 && amendForm.totalValue
          ? parseFloat(amendForm.totalValue)
          : undefined,
        currency: amendForm.currency || undefined,
        costCenter: amendForm.costCenter || undefined,
        glAccount: amendForm.glAccount || undefined,
        notes: amendForm.notes || undefined,
        lines: lines.length > 0 ? lines : undefined,
      });
      toast({ title: "Contract amended", description: `Now at version ${(amendTarget.amendmentVersion || 1) + 1}.` });
      setAmendOpen(false);
      setAmendTarget(null);
      loadContracts();
      if (detail?.id === amendTarget.id) {
        openDetail(amendTarget);
      }
    } catch (err) {
      toast({
        title: "Amend failed",
        description: err instanceof Error ? err.message : "Could not amend contract",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  async function handleActivate(id: number) {
    try {
      setActionId(id);
      await contractApi.activate(id);
      toast({ title: "Contract activated" });
      loadContracts();
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to activate contract",
        variant: "destructive",
      });
    } finally {
      setActionId(null);
    }
  }

  async function handleCancel(id: number) {
    try {
      setActionId(id);
      await contractApi.cancel(id);
      toast({ title: "Contract cancelled" });
      loadContracts();
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to cancel contract",
        variant: "destructive",
      });
    } finally {
      setActionId(null);
    }
  }

  function LineEditor({
    lines,
    onChange,
  }: {
    lines: LineForm[];
    onChange: (lines: LineForm[]) => void;
  }) {
    return (
      <div className="space-y-2 rounded border border-gray-100 p-3">
        <div className="flex items-center justify-between">
          <Label className="text-xs font-medium">Catalog lines</Label>
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="h-7 text-[10px]"
            onClick={() => onChange([...lines, emptyLine()])}
          >
            <Plus className="h-3 w-3 mr-1" /> Add line
          </Button>
        </div>
        <p className="text-[10px] text-gray-400">
          Optional SKUs. Baseline (list) price enables savings vs contracted price.
        </p>
        {lines.map((line, idx) => (
          <div key={line.id ?? idx} className="grid grid-cols-12 gap-1.5 items-end">
            <div className="col-span-2 space-y-1">
              <Label className="text-[10px] text-gray-400">Code</Label>
              <Input
                className="h-7 text-[11px]"
                value={line.itemCode}
                onChange={(e) => {
                  const next = [...lines];
                  next[idx] = { ...line, itemCode: e.target.value };
                  onChange(next);
                }}
              />
            </div>
            <div className="col-span-3 space-y-1">
              <Label className="text-[10px] text-gray-400">Name</Label>
              <Input
                className="h-7 text-[11px]"
                value={line.itemName}
                onChange={(e) => {
                  const next = [...lines];
                  next[idx] = { ...line, itemName: e.target.value };
                  onChange(next);
                }}
              />
            </div>
            <div className="col-span-1 space-y-1">
              <Label className="text-[10px] text-gray-400">Qty</Label>
              <Input
                type="number"
                min="1"
                className="h-7 text-[11px]"
                value={line.quantity}
                onChange={(e) => {
                  const next = [...lines];
                  next[idx] = { ...line, quantity: e.target.value };
                  onChange(next);
                }}
              />
            </div>
            <div className="col-span-2 space-y-1">
              <Label className="text-[10px] text-gray-400">Price</Label>
              <Input
                type="number"
                min="0"
                step="0.01"
                className="h-7 text-[11px]"
                value={line.unitPrice}
                onChange={(e) => {
                  const next = [...lines];
                  next[idx] = { ...line, unitPrice: e.target.value };
                  onChange(next);
                }}
              />
            </div>
            <div className="col-span-3 space-y-1">
              <Label className="text-[10px] text-gray-400">Baseline</Label>
              <Input
                type="number"
                min="0"
                step="0.01"
                className="h-7 text-[11px]"
                placeholder="List $"
                value={line.baselineUnitPrice}
                onChange={(e) => {
                  const next = [...lines];
                  next[idx] = { ...line, baselineUnitPrice: e.target.value };
                  onChange(next);
                }}
              />
            </div>
            <div className="col-span-1">
              {lines.length > 1 && (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="h-7 w-7 p-0 text-gray-400"
                  onClick={() => onChange(lines.filter((_, i) => i !== idx))}
                >
                  <XCircle className="h-3.5 w-3.5" />
                </Button>
              )}
            </div>
          </div>
        ))}
      </div>
    );
  }

  return (
    <RequireAccess permission="contracts:read" anyOf={["contracts:manage"]}>
      <DashboardLayout>
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h1 className="text-xl font-semibold text-gray-900">Contracts</h1>
              <p className="text-xs text-gray-500 mt-0.5">
                Standing vendor agreements with amendments and savings tracking
              </p>
            </div>
            {canManage && (
              <Button size="sm" className="text-xs h-8 gap-1.5" onClick={() => setDialogOpen(true)}>
                <Plus className="h-3.5 w-3.5" /> New Contract
              </Button>
            )}
          </div>

          <div className="border border-gray-200 rounded overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3 border-b border-gray-100">
              <p className="text-sm font-medium text-gray-700">All Contracts</p>
              <div className="flex gap-2">
                <div className="relative">
                  <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-400" />
                  <Input
                    type="search"
                    placeholder="Search contracts..."
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    className="pl-8 w-[200px] h-8 text-xs border-gray-200"
                  />
                </div>
                <Select value={statusFilter} onValueChange={setStatusFilter}>
                  <SelectTrigger className="h-8 text-xs w-[130px]">
                    <SelectValue placeholder="Filter" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ALL">All Statuses</SelectItem>
                    <SelectItem value="DRAFT">Draft</SelectItem>
                    <SelectItem value="ACTIVE">Active</SelectItem>
                    <SelectItem value="EXPIRED">Expired</SelectItem>
                    <SelectItem value="CANCELLED">Cancelled</SelectItem>
                  </SelectContent>
                </Select>
              </div>
            </div>
            <Table>
              <TableHeader>
                <TableRow className="hover:bg-transparent">
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Contract</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Vendor</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Value</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Remaining</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Savings</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Status</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Term</TableHead>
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
                    <FileSignature className="h-6 w-6 text-gray-300 mx-auto mb-2" />
                    <p className="text-xs font-medium text-gray-500">No contracts found.</p>
                    <p className="text-[10px] text-gray-400 mt-0.5">
                      Create a standing agreement to release POs against it without an RFQ.
                    </p>
                  </TableCell></TableRow>
                ) : filtered.map((c) => (
                  <TableRow
                    key={c.id}
                    className="hover:bg-gray-50 transition-colors cursor-pointer"
                    onClick={() => openDetail(c)}
                  >
                    <TableCell className="py-2.5">
                      <p className="text-xs font-medium font-mono">{c.contractNumber}</p>
                      <p className="text-[10px] text-gray-400 truncate max-w-[180px]">{c.title}</p>
                      <p className="text-[10px] text-indigo-600 mt-0.5">
                        v{c.amendmentVersion || 1}
                        {(c.lines?.length ?? 0) > 0 ? ` · ${c.lines!.length} line${c.lines!.length !== 1 ? "s" : ""}` : ""}
                      </p>
                    </TableCell>
                    <TableCell className="text-xs text-gray-600 py-2.5">{c.vendorName || `Vendor #${c.vendorId}`}</TableCell>
                    <TableCell className="text-xs font-semibold text-gray-900 py-2.5">
                      {money(c.currency, c.totalValue)}
                    </TableCell>
                    <TableCell className="text-xs text-gray-600 py-2.5">
                      {money(c.currency, c.remainingValue)}
                    </TableCell>
                    <TableCell className="text-xs py-2.5">
                      <p className="text-emerald-700 font-medium">
                        {Number(c.realizedSavings || 0) > 0 ? money(c.currency, c.realizedSavings) : "—"}
                      </p>
                      {Number(c.potentialSavings || 0) > 0 && (
                        <p className="text-[10px] text-gray-400">potential {money(c.currency, c.potentialSavings)}</p>
                      )}
                    </TableCell>
                    <TableCell className="py-2.5"><StatusChip status={c.status} /></TableCell>
                    <TableCell className="text-[10px] text-gray-500 py-2.5">
                      {c.startDate ? new Date(c.startDate).toLocaleDateString() : "—"}
                      {" – "}
                      {c.endDate ? new Date(c.endDate).toLocaleDateString() : "—"}
                    </TableCell>
                    {canManage && (
                      <TableCell className="py-2.5 text-right" onClick={(e) => e.stopPropagation()}>
                        <DropdownMenu>
                          <DropdownMenuTrigger asChild>
                            <Button variant="ghost" size="sm" className="h-7 w-7 p-0">
                              <MoreHorizontal className="h-3.5 w-3.5" />
                            </Button>
                          </DropdownMenuTrigger>
                          <DropdownMenuContent align="end" className="text-xs">
                            <DropdownMenuLabel className="text-xs">Actions</DropdownMenuLabel>
                            <DropdownMenuSeparator />
                            <DropdownMenuItem className="text-xs" onClick={() => openDetail(c)}>
                              View details
                            </DropdownMenuItem>
                            {(c.status === "DRAFT" || c.status === "EXPIRED") && (
                              <DropdownMenuItem
                                className="text-xs"
                                disabled={actionId === c.id}
                                onClick={() => handleActivate(c.id)}
                              >
                                Activate
                              </DropdownMenuItem>
                            )}
                            {c.status === "ACTIVE" && (
                              <DropdownMenuItem className="text-xs" onClick={() => openAmend(c)}>
                                Amend
                              </DropdownMenuItem>
                            )}
                            {c.status !== "CANCELLED" && (
                              <DropdownMenuItem
                                className="text-xs text-red-600"
                                disabled={actionId === c.id}
                                onClick={() => handleCancel(c.id)}
                              >
                                <XCircle className="mr-1.5 h-3.5 w-3.5" /> Cancel
                              </DropdownMenuItem>
                            )}
                          </DropdownMenuContent>
                        </DropdownMenu>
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
              <DialogTitle className="text-sm font-semibold">New Contract</DialogTitle>
              <DialogDescription className="text-xs">
                Standing agreements can be activated, then referenced when creating release POs.
              </DialogDescription>
            </DialogHeader>
            <form onSubmit={handleCreate} className="space-y-3">
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Title *</Label>
                <Input
                  value={formData.title}
                  onChange={(e) => setFormData({ ...formData, title: e.target.value })}
                  placeholder="e.g. Annual office supplies agreement"
                  required
                  className="h-8 text-xs border-gray-200"
                />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Vendor *</Label>
                  <Select value={formData.vendorId} onValueChange={(v) => setFormData({ ...formData, vendorId: v })}>
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Select vendor" />
                    </SelectTrigger>
                    <SelectContent>
                      {vendors.map((v) => (
                        <SelectItem key={v.id} value={v.id}>{v.name}</SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Contract #</Label>
                  <Input
                    value={formData.contractNumber}
                    onChange={(e) => setFormData({ ...formData, contractNumber: e.target.value })}
                    placeholder="Auto if blank"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Total Value</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={formData.totalValue}
                    onChange={(e) => setFormData({ ...formData, totalValue: e.target.value })}
                    required={!formData.lines.some((l) => l.itemName.trim())}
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
              <LineEditor
                lines={formData.lines}
                onChange={(lines) => setFormData({ ...formData, lines })}
              />
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Start Date</Label>
                  <Input
                    type="date"
                    value={formData.startDate}
                    onChange={(e) => setFormData({ ...formData, startDate: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">End Date</Label>
                  <Input
                    type="date"
                    value={formData.endDate}
                    onChange={(e) => setFormData({ ...formData, endDate: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Cost Center</Label>
                  <Input
                    value={formData.costCenter}
                    onChange={(e) => setFormData({ ...formData, costCenter: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">GL Account</Label>
                  <Input
                    value={formData.glAccount}
                    onChange={(e) => setFormData({ ...formData, glAccount: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Notes</Label>
                <Textarea
                  value={formData.notes}
                  onChange={(e) => setFormData({ ...formData, notes: e.target.value })}
                  rows={2}
                  className="text-xs border-gray-200 resize-none"
                />
              </div>
              <DialogFooter className="gap-2 sm:gap-0 pt-1">
                <Button type="button" variant="outline" size="sm" className="h-8 text-xs" onClick={() => setDialogOpen(false)}>
                  Cancel
                </Button>
                <Button type="submit" size="sm" className="h-8 text-xs" disabled={saving}>
                  {saving && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                  Create Contract
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>

        <Dialog open={!!detail} onOpenChange={(o) => !o && setDetail(null)}>
          <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto rounded">
            <DialogHeader>
              <DialogTitle className="text-sm font-semibold font-mono">{detail?.contractNumber}</DialogTitle>
              <DialogDescription className="text-xs">
                {detail?.title} · v{detail?.amendmentVersion || 1}
              </DialogDescription>
            </DialogHeader>
            {detail && (
              <div className="space-y-3 text-xs">
                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <p className="text-gray-500">Vendor</p>
                    <p className="font-medium mt-0.5">{detail.vendorName || `Vendor #${detail.vendorId}`}</p>
                  </div>
                  <div>
                    <p className="text-gray-500">Status</p>
                    <div className="mt-0.5"><StatusChip status={detail.status} /></div>
                  </div>
                  <div>
                    <p className="text-gray-500">Total / Remaining</p>
                    <p className="font-medium mt-0.5">
                      {money(detail.currency, detail.totalValue)} / {money(detail.currency, detail.remainingValue)}
                    </p>
                  </div>
                  <div>
                    <p className="text-gray-500">Savings</p>
                    <p className="font-medium text-emerald-700 mt-0.5">
                      Realized {money(detail.currency, detail.realizedSavings)}
                    </p>
                    {Number(detail.potentialSavings || 0) > 0 && (
                      <p className="text-[10px] text-gray-400">
                        Potential {money(detail.currency, detail.potentialSavings)}
                      </p>
                    )}
                  </div>
                </div>
                {(detail.lines?.length ?? 0) > 0 && (
                  <div>
                    <p className="text-gray-500 mb-1">Catalog lines</p>
                    <div className="border rounded divide-y">
                      {detail.lines!.map((l) => (
                        <div key={l.id ?? l.lineNumber} className="px-2 py-1.5 flex justify-between gap-2">
                          <span>
                            {l.itemName} × {l.quantity}
                            <span className="text-gray-400 ml-1">
                              (open {l.remainingQuantity ?? l.quantity})
                            </span>
                            {l.baselineUnitPrice != null && (
                              <span className="text-[10px] text-gray-400 block">
                                list {l.baselineUnitPrice} → contract {l.unitPrice}
                              </span>
                            )}
                          </span>
                          <span className="font-medium text-right">
                            {money(detail.currency, l.lineTotal)}
                            {Number(l.potentialSavings || 0) > 0 && (
                              <span className="block text-[10px] text-emerald-600">
                                save {money(detail.currency, l.potentialSavings)}
                              </span>
                            )}
                          </span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
                {amendments.length > 0 && (
                  <div>
                    <p className="text-gray-500 mb-1">Amendment history</p>
                    <div className="border rounded divide-y">
                      {amendments.map((a) => (
                        <div key={a.id} className="px-2 py-1.5">
                          <div className="flex justify-between gap-2">
                            <span className="font-medium">v{a.amendmentVersion}</span>
                            <span className="text-gray-400">
                              {a.amendedAt ? new Date(a.amendedAt).toLocaleString() : "—"}
                            </span>
                          </div>
                          <p className="text-gray-600 mt-0.5">{a.reason}</p>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            )}
            <DialogFooter className="gap-2 sm:gap-0">
              {detail?.status === "ACTIVE" && canManage && (
                <Button
                  size="sm"
                  className="text-xs"
                  onClick={() => {
                    openAmend(detail);
                    setDetail(null);
                  }}
                >
                  Amend
                </Button>
              )}
              <Button variant="outline" size="sm" className="text-xs" onClick={() => setDetail(null)}>
                Close
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        <Dialog open={amendOpen} onOpenChange={(o) => !o && setAmendOpen(false)}>
          <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto rounded">
            <DialogHeader>
              <DialogTitle className="text-sm font-semibold">
                Amend {amendTarget?.contractNumber}
              </DialogTitle>
              <DialogDescription className="text-xs">
                Snapshots the current contract, bumps the version, and preserves released quantities.
              </DialogDescription>
            </DialogHeader>
            <form onSubmit={handleAmend} className="space-y-3">
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Reason *</Label>
                <Textarea
                  value={amendReason}
                  onChange={(e) => setAmendReason(e.target.value)}
                  rows={2}
                  required
                  placeholder="e.g. Extend term and adjust catalog pricing"
                  className="text-xs border-gray-200 resize-none"
                />
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Title</Label>
                <Input
                  value={amendForm.title}
                  onChange={(e) => setAmendForm({ ...amendForm, title: e.target.value })}
                  className="h-8 text-xs border-gray-200"
                />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Start Date</Label>
                  <Input
                    type="date"
                    value={amendForm.startDate}
                    onChange={(e) => setAmendForm({ ...amendForm, startDate: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">End Date</Label>
                  <Input
                    type="date"
                    value={amendForm.endDate}
                    onChange={(e) => setAmendForm({ ...amendForm, endDate: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              {(amendTarget?.lines?.length ?? 0) === 0 && (
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Total Value</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={amendForm.totalValue}
                    onChange={(e) => setAmendForm({ ...amendForm, totalValue: e.target.value })}
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              )}
              <LineEditor
                lines={amendForm.lines}
                onChange={(lines) => setAmendForm({ ...amendForm, lines })}
              />
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Notes</Label>
                <Textarea
                  value={amendForm.notes}
                  onChange={(e) => setAmendForm({ ...amendForm, notes: e.target.value })}
                  rows={2}
                  className="text-xs border-gray-200 resize-none"
                />
              </div>
              <DialogFooter className="gap-2 sm:gap-0">
                <Button type="button" variant="outline" size="sm" className="h-8 text-xs" onClick={() => setAmendOpen(false)}>
                  Cancel
                </Button>
                <Button type="submit" size="sm" className="h-8 text-xs" disabled={saving}>
                  {saving && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                  Apply Amendment
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>
      </DashboardLayout>
    </RequireAccess>
  );
}
