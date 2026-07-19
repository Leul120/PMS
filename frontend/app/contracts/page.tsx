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
import { contractApi, vendorApi, type ContractDto } from "@/lib/api";
import {
  FileSignature, Loader2, MoreHorizontal, Plus, Search, XCircle,
} from "lucide-react";

const STATUS_STYLES: Record<string, string> = {
  DRAFT: "bg-gray-100 text-gray-600",
  ACTIVE: "bg-emerald-100 text-emerald-700",
  EXPIRED: "bg-amber-100 text-amber-700",
  CANCELLED: "bg-red-100 text-red-700",
};

function StatusBadge({ status }: { status: string }) {
  const cls = STATUS_STYLES[status] || "bg-gray-100 text-gray-600";
  return (
    <span className={`inline-flex px-1.5 py-0.5 rounded text-[10px] font-medium ${cls}`}>
      {status}
    </span>
  );
}

function emptyForm() {
  return {
    title: "",
    vendorId: "",
    contractNumber: "",
    startDate: "",
    endDate: "",
    totalValue: "",
    currency: "USD",
    costCenter: "",
    glAccount: "",
    notes: "",
  };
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

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    if (!formData.vendorId) {
      toast({ title: "Vendor required", description: "Select a vendor for this contract.", variant: "destructive" });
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
        totalValue: parseFloat(formData.totalValue),
        currency: formData.currency || undefined,
        costCenter: formData.costCenter || undefined,
        glAccount: formData.glAccount || undefined,
        notes: formData.notes || undefined,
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

  return (
    <RequireAccess permission="contracts:read" anyOf={["contracts:manage"]}>
      <DashboardLayout>
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h1 className="text-xl font-semibold text-gray-900">Contracts</h1>
              <p className="text-xs text-gray-500 mt-0.5">
                Standing vendor agreements that purchase orders can be released against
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
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Status</TableHead>
                  <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Term</TableHead>
                  {canManage && (
                    <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2 text-right">Actions</TableHead>
                  )}
                </TableRow>
              </TableHeader>
              <TableBody>
                {loading ? (
                  <TableRow><TableCell colSpan={7} className="text-center py-12">
                    <Loader2 className="h-5 w-5 animate-spin mx-auto text-gray-400" />
                  </TableCell></TableRow>
                ) : filtered.length === 0 ? (
                  <TableRow><TableCell colSpan={7} className="text-center py-12">
                    <FileSignature className="h-6 w-6 text-gray-300 mx-auto mb-2" />
                    <p className="text-xs font-medium text-gray-500">No contracts found.</p>
                    <p className="text-[10px] text-gray-400 mt-0.5">
                      Create a standing agreement to release POs against it without an RFQ.
                    </p>
                  </TableCell></TableRow>
                ) : filtered.map((c) => (
                  <TableRow key={c.id} className="hover:bg-gray-50 transition-colors">
                    <TableCell className="py-2.5">
                      <p className="text-xs font-medium font-mono">{c.contractNumber}</p>
                      <p className="text-[10px] text-gray-400 truncate max-w-[180px]">{c.title}</p>
                    </TableCell>
                    <TableCell className="text-xs text-gray-600 py-2.5">{c.vendorName || `Vendor #${c.vendorId}`}</TableCell>
                    <TableCell className="text-xs font-semibold text-gray-900 py-2.5">
                      {c.currency} {Number(c.totalValue || 0).toLocaleString()}
                    </TableCell>
                    <TableCell className="text-xs text-gray-600 py-2.5">
                      {c.currency} {Number(c.remainingValue || 0).toLocaleString()}
                    </TableCell>
                    <TableCell className="py-2.5"><StatusBadge status={c.status} /></TableCell>
                    <TableCell className="text-[10px] text-gray-500 py-2.5">
                      {c.startDate ? new Date(c.startDate).toLocaleDateString() : "—"}
                      {" – "}
                      {c.endDate ? new Date(c.endDate).toLocaleDateString() : "—"}
                    </TableCell>
                    {canManage && (
                      <TableCell className="py-2.5 text-right">
                        <DropdownMenu>
                          <DropdownMenuTrigger asChild>
                            <Button variant="ghost" size="sm" className="h-7 w-7 p-0">
                              <MoreHorizontal className="h-3.5 w-3.5" />
                            </Button>
                          </DropdownMenuTrigger>
                          <DropdownMenuContent align="end" className="text-xs">
                            <DropdownMenuLabel className="text-xs">Actions</DropdownMenuLabel>
                            <DropdownMenuSeparator />
                            {(c.status === "DRAFT" || c.status === "EXPIRED") && (
                              <DropdownMenuItem
                                className="text-xs"
                                disabled={actionId === c.id}
                                onClick={() => handleActivate(c.id)}
                              >
                                Activate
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
                    <SelectTrigger className="h-8 text-xs border-gray-200">
                      <SelectValue placeholder="Select vendor" />
                    </SelectTrigger>
                    <SelectContent>
                      {vendors.map((v) => (
                        <SelectItem key={v.id} value={v.id} className="text-xs">{v.name}</SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Contract Number</Label>
                  <Input
                    value={formData.contractNumber}
                    onChange={(e) => setFormData({ ...formData, contractNumber: e.target.value })}
                    placeholder="Auto-generated if blank"
                    className="h-8 text-xs border-gray-200"
                  />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs font-medium">Total Value *</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={formData.totalValue}
                    onChange={(e) => setFormData({ ...formData, totalValue: e.target.value })}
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
      </DashboardLayout>
    </RequireAccess>
  );
}
