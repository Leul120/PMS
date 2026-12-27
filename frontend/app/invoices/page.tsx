"use client";

import { useState, useEffect, useCallback } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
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
import { invoiceApi, paymentBatchApi, disputeApi, poApi, threeWayMatchApi, deliveryApi, getCompanyNameMap, invoiceStatusQuery } from "@/lib/api";
import { displayVendorName, formatPoRef, formatInvRef, formatDelRef } from "@/lib/display";
import { formatMoney } from "@/lib/format";
import { StatusChip } from "@/components/status-chip";
import { PAGE_SIZE, SEARCH_DEBOUNCE_MS } from "@/lib/list-constants";
import { useToast } from "@/hooks/use-toast";
import { useAuthStore, isVendorRole } from "@/lib/auth-store";
import { PaginationControls } from "@/components/ui/pagination-controls";
import { RequireAccess } from "@/components/require-role";
import { useListDeepLink } from "@/hooks/use-list-deep-link";
import { ProcurementPipelineBanner } from "@/components/procurement-pipeline-banner";
import { WorkflowNextStep } from "@/components/workflow-next-step";
import { RecordPaymentDialog } from "./record-payment-dialog";

import {
  FileText, Plus, Search, Scale, AlertTriangle, CheckCircle,
  Loader2, XCircle, MessageSquare, Receipt, Clock, Filter, ShieldCheck, History, Layers3, UserCheck,
  Download, Upload, FileSearch,
} from "lucide-react";

interface Invoice {
  id: string;
  invoiceNumber?: string;
  poId: string;
  poNumber?: string;
  vendorId?: string;
  companyName?: string;
  invoiceAmount: number;
  amountPaid?: number;
  openBalance?: number;
  status: string;
  discrepancyFlag?: boolean;
  createdAt?: string;
  dueDate?: string;
  currency?: string;
  vendorInvoiceNumber?: string;
  description?: string;
  paymentHold?: boolean;
  paymentHoldReason?: string;
  lines?: any[];
  assignedApproverId?: string;
  approvalDueAt?: string;
  approvalEscalatedAt?: string;
}

function normalizeInvoice(inv: any, vendorMap?: Map<string, string>, vendorFallback?: string): Invoice {
  const vendorId = String(inv.vendorId || vendorFallback || "");
  const amount = Number(inv.invoiceAmount || inv.amount || 0);
  const amountPaid = Number(inv.amountPaid || 0);
  const openBalance =
    inv.openBalance != null
      ? Number(inv.openBalance)
      : Math.max(0, amount - amountPaid);
  return {
    id: String(inv.id || inv.invoiceId),
    invoiceNumber: formatInvRef(inv.id || inv.invoiceId, inv.invoiceNumber || inv.vendorInvoiceNumber),
    poId: String(inv.poId || inv.purchaseOrderId || ""),
    poNumber: inv.poNumber || (inv.poId ? formatPoRef(inv.poId) : "--"),
    vendorId,
    companyName:
      inv.companyName ||
      (vendorMap ? displayVendorName(vendorId, { map: vendorMap }) : undefined) ||
      (vendorFallback ? "My Company" : undefined),
    invoiceAmount: amount,
    amountPaid,
    openBalance,
    status: inv.status || "PENDING",
    discrepancyFlag: inv.discrepancyFlag ?? false,
    createdAt: inv.createdAt || inv.invoiceDate,
    dueDate: inv.dueDate || undefined,
    currency: inv.currency || undefined,
    vendorInvoiceNumber: inv.vendorInvoiceNumber || undefined,
    description: inv.description || undefined,
    paymentHold: inv.paymentHold ?? false,
    paymentHoldReason: inv.paymentHoldReason || undefined,
    lines: inv.lines || [],
    assignedApproverId: inv.assignedApproverId != null ? String(inv.assignedApproverId) : undefined,
    approvalDueAt: inv.approvalDueAt || undefined,
    approvalEscalatedAt: inv.approvalEscalatedAt || undefined,
  };
}

function invoiceStatusKey(status?: string) {
  return (status || "").toUpperCase().replace(/[\s-]+/g, "_");
}

function canRecordPaymentOn(status?: string) {
  const s = invoiceStatusKey(status);
  return s === "APPROVED" || s === "VALIDATED" || s === "PARTIALLY_PAID";
}

export default function InvoicesPage() {
  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [filteredInvoices, setFilteredInvoices] = useState<Invoice[]>([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);

  // Submit invoice dialog (VENDOR)
  const [submitOpen, setSubmitOpen] = useState(false);
  const [submitPoId, setSubmitPoId] = useState("");
  const [submitAmount, setSubmitAmount] = useState("");
  const [submitLoading, setSubmitLoading] = useState(false);
  const [availablePOs, setAvailablePOs] = useState<any[]>([]);

  // 3-way match dialog (OFFICER)
  const [matchOpen, setMatchOpen] = useState(false);
  const [matchInvoice, setMatchInvoice] = useState<Invoice | null>(null);
  const [matchDeliveryId, setMatchDeliveryId] = useState("");
  const [matchPoAmount, setMatchPoAmount] = useState("");
  const [matchPoQuantity, setMatchPoQuantity] = useState("");
  const [matchLoading, setMatchLoading] = useState(false);
  const [matchResult, setMatchResult] = useState<{ status: string; mismatchReason?: string } | null>(null);
  // Deliveries for the selected invoice's PO
  const [poDeliveries, setPoDeliveries] = useState<any[]>([]);

  // Dispute dialog
  const [disputeOpen, setDisputeOpen] = useState(false);
  const [disputeInvoice, setDisputeInvoice] = useState<Invoice | null>(null);
  const [disputeReason, setDisputeReason] = useState("");
  const [disputeLoading, setDisputeLoading] = useState(false);
  const [detailInvoice, setDetailInvoice] = useState<Invoice | null>(null);
  const [awaitingPoId, setAwaitingPoId] = useState<string | null>(null);
  const [awaitingPoLabel, setAwaitingPoLabel] = useState("");
  const [paymentInvoice, setPaymentInvoice] = useState<Invoice | null>(null);
  const [paymentHistory, setPaymentHistory] = useState<any[]>([]);
  const [submitVendorInvoiceNumber, setSubmitVendorInvoiceNumber] = useState("");
  const [submitDueDate, setSubmitDueDate] = useState("");
  const [submitCurrency, setSubmitCurrency] = useState("USD");
  const [submitLines, setSubmitLines] = useState<Array<{ itemCode: string; description: string; quantity: string; unitPrice: string; taxAmount: string }>>([]);
  const [submitSourceFile, setSubmitSourceFile] = useState<File | null>(null);
  const [eInvoiceLoading, setEInvoiceLoading] = useState(false);
  const [eInvoiceWarnings, setEInvoiceWarnings] = useState<string[]>([]);
  const [invoiceDocuments, setInvoiceDocuments] = useState<any[]>([]);
  const [documentFile, setDocumentFile] = useState<File | null>(null);
  const [documentType, setDocumentType] = useState("SUPPORTING_DOCUMENT");
  const [documentLoading, setDocumentLoading] = useState(false);
  const [auditHistory, setAuditHistory] = useState<any[]>([]);
  const [adjustments, setAdjustments] = useState<any[]>([]);
  const [adjustmentOpen, setAdjustmentOpen] = useState(false);
  const [adjustmentType, setAdjustmentType] = useState<"CREDIT" | "DEBIT">("CREDIT");
  const [adjustmentAmount, setAdjustmentAmount] = useState("");
  const [adjustmentReference, setAdjustmentReference] = useState("");
  const [adjustmentReason, setAdjustmentReason] = useState("");
  const [adjustmentLoading, setAdjustmentLoading] = useState(false);
  const [correctionOpen, setCorrectionOpen] = useState(false);
  const [correctionAmount, setCorrectionAmount] = useState("");
  const [correctionVendorNumber, setCorrectionVendorNumber] = useState("");
  const [correctionReason, setCorrectionReason] = useState("");
  const [correctionFile, setCorrectionFile] = useState<File | null>(null);
  const [correctionLoading, setCorrectionLoading] = useState(false);
  const [disputeEvidenceFile, setDisputeEvidenceFile] = useState<File | null>(null);
  const [holdReason, setHoldReason] = useState("");
  const [approvalQueueOpen, setApprovalQueueOpen] = useState(false);
  const [approvalQueue, setApprovalQueue] = useState<Invoice[]>([]);
  const [approvalLoading, setApprovalLoading] = useState(false);
  const [approvalComment, setApprovalComment] = useState("");
  const [approvalTarget, setApprovalTarget] = useState<Invoice | null>(null);
  const [approvalAction, setApprovalAction] = useState<"approve" | "reject" | null>(null);
  const [batchOpen, setBatchOpen] = useState(false);
  const [paymentBatches, setPaymentBatches] = useState<any[]>([]);
  const [selectedBatchInvoices, setSelectedBatchInvoices] = useState<string[]>([]);
  const [batchDate, setBatchDate] = useState(new Date().toISOString().slice(0, 10));
  const [batchNotes, setBatchNotes] = useState("");
  const [batchLoading, setBatchLoading] = useState(false);

  // Resolve dispute dialog
  const [resolveOpen, setResolveOpen] = useState(false);
  const [resolveInvoice, setResolveInvoice] = useState<Invoice | null>(null);
  const [resolveResolution, setResolveResolution] = useState("");
  const [resolveOutcome, setResolveOutcome] = useState<"APPROVE_INVOICE" | "REJECT_INVOICE" | "REQUEST_CORRECTION">("APPROVE_INVOICE");
  const [resolveLoading, setResolveLoading] = useState(false);
  const [resolveDisputeId, setResolveDisputeId] = useState<string | null>(null);
  const [resolveDisputeDesc, setResolveDisputeDesc] = useState<string>("");
  const [resolveEvidenceDocs, setResolveEvidenceDocs] = useState<any[]>([]);
  const [paymentPendingAdjustments, setPaymentPendingAdjustments] = useState(false);

  const { toast } = useToast();
  const router = useRouter();
  const searchParams = useSearchParams();
  const user = useAuthStore((state) => state.user);
  const roleFamily = useAuthStore((state) => state.roleFamily);
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const hasRole = useAuthStore((state) => state.hasRole);
  const isVendor = isVendorRole(user?.role || user?.roleName, roleFamily);
  const canValidate = hasPermission("three-way-match:validate");
  const canDispute = hasPermission("invoices:dispute");
  const canResolveDispute = hasPermission("disputes:resolve");
  const canMarkPaid = hasPermission("invoices:mark-paid");
  const canSubmitInvoice = hasPermission("invoices:create");
  const canApproveInvoice = hasPermission("invoices:approve");
  const canManagePayments = hasPermission("payments:manage");

  const loadInvoices = useCallback(async (page = 0) => {
    try {
      setLoading(true);

      if (isVendor) {
        const vendorId = user?.id || user?.userId;
        if (!vendorId) { setInvoices([]); setFilteredInvoices([]); return; }

        const raw = await invoiceApi.getByVendor(vendorId).catch(() => []);
        const vendorMap = await getCompanyNameMap();
        let normalised = (raw as any[]).map((inv: any) =>
          normalizeInvoice(inv, vendorMap, String(vendorId))
        );
        if (statusFilter !== "ALL") {
          normalised = normalised.filter((inv) => invoiceStatusKey(inv.status) === statusFilter);
        }
        if (debouncedSearch.trim()) {
          const q = debouncedSearch.toLowerCase();
          normalised = normalised.filter(
            (inv) =>
              inv.invoiceNumber?.toLowerCase().includes(q) ||
              inv.poNumber?.toLowerCase().includes(q) ||
              inv.status?.toLowerCase().includes(q)
          );
        }
        setInvoices(normalised);
        setFilteredInvoices(normalised);
        setTotalPages(1);
        setTotalElements(normalised.length);
      } else {
        const [response, vendorMap] = await Promise.all([
          invoiceApi.getAll({
            page,
            size: PAGE_SIZE,
            search: debouncedSearch,
            ...invoiceStatusQuery(statusFilter),
            sort: "id-desc",
          }),
          getCompanyNameMap(),
        ]);
        const normalised = (response.content ?? []).map((inv: any) =>
          normalizeInvoice(inv, vendorMap)
        );
        setInvoices(normalised);
        setFilteredInvoices(normalised);
        setTotalPages(response.totalPages ?? 0);
        setTotalElements(response.totalElements ?? 0);
      }
    } catch {
      setInvoices([]);
      setFilteredInvoices([]);
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, statusFilter, isVendor, user]);

  async function loadPOs() {
    try {
      const pos = await poApi.getAllList().catch(() => []);
      // Only approved POs can have invoices submitted
      setAvailablePOs(
        (pos as any[])
          .filter((po: any) =>
            po.status?.toLowerCase().includes("approved") ||
            po.status?.toLowerCase() === "delivered"
          )
          .map((po: any) => ({
            id: String(po.id || po.poId),
            poNumber: formatPoRef(po.poId || po.id, po.poNumber),
            totalAmount: Number(po.totalAmount) || 0,
            vendorId: String(po.vendorId || ""),
          }))
      );
    } catch {
      setAvailablePOs([]);
    }
  }

  useEffect(() => {
    const timer = setTimeout(() => setDebouncedSearch(searchQuery), SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  useEffect(() => {
    if (!hasPermission("invoices:read")) return;
    if (!isVendor) setCurrentPage(0);
  }, [debouncedSearch, statusFilter, isVendor]);

  useEffect(() => {
    if (!hasPermission("invoices:read")) return;
    loadInvoices(currentPage);
    loadPOs();
  }, [user, currentPage, loadInvoices]);

  useEffect(() => {
    if (!detailInvoice?.id) {
      setInvoiceDocuments([]);
      return;
    }
    let cancelled = false;
    invoiceApi.listDocuments(detailInvoice.id)
      .then((rows) => { if (!cancelled) setInvoiceDocuments(rows); })
      .catch(() => { if (!cancelled) setInvoiceDocuments([]); });
    return () => { cancelled = true; };
  }, [detailInvoice?.id]);

  useListDeepLink(invoices, loading, (inv) => {
    setDetailInvoice(inv);
    loadPaymentHistory(inv.id);
    loadAuditHistory(inv.id);
    loadAdjustments(inv.id);
  }, {
    paramNames: ["id", "poId"],
    resolve: async (paramName, value) => {
      const vendorMap = await getCompanyNameMap().catch(() => new Map<string, string>());
      const mapOne = (inv: any): Invoice => {
        const vendorId = String(inv.vendorId || "");
        return {
          id: String(inv.id || inv.invoiceId),
          invoiceNumber: formatInvRef(inv.id || inv.invoiceId, inv.invoiceNumber),
          poId: String(inv.poId || inv.purchaseOrderId || ""),
          poNumber: inv.poNumber || (inv.poId ? formatPoRef(inv.poId) : "--"),
          vendorId,
          companyName: displayVendorName(vendorId, { name: inv.companyName, map: vendorMap }),
          invoiceAmount: Number(inv.invoiceAmount || inv.amount || 0),
          status: inv.status || "PENDING",
          discrepancyFlag: inv.discrepancyFlag ?? false,
          createdAt: inv.createdAt || inv.invoiceDate,
        };
      };

      if (paramName === "poId") {
        const list = await invoiceApi.getByPO(value).catch(() => []);
        if (!Array.isArray(list) || list.length === 0) return null;
        return mapOne(list[0]);
      }

      const byId = await invoiceApi.getById(value).catch(() => null);
      if (byId) return mapOne(byId);

      const page = await invoiceApi.getAll({ page: 0, size: 200, sort: "id-desc" }).catch(() => null);
      const hit = (page?.content ?? []).find(
        (row: any) => String(row.id || row.invoiceId) === value
      );
      return hit ? mapOne(hit) : null;
    },
    onMiss: (paramName, value) => {
      if (paramName !== "poId") return;
      if (canSubmitInvoice) {
        setAwaitingPoId(null);
        setSubmitPoId(value);
        setSubmitOpen(true);
        return;
      }
      setAwaitingPoId(value);
      setAwaitingPoLabel("");
      poApi
        .getById(value)
        .then((po) => {
          setAwaitingPoLabel(formatPoRef(po?.poId || po?.id || value, po?.poNumber));
        })
        .catch(() => setAwaitingPoLabel(formatPoRef(value)));
    },
  });

  // Dispute notifications: /invoices?disputeId=… → open resolve dialog
  useEffect(() => {
    const disputeId = searchParams.get("disputeId");
    if (!disputeId || loading) return;
    let cancelled = false;

    (async () => {
      try {
        const d = await disputeApi.getById(disputeId).catch(() => null);
        if (cancelled || !d) {
          if (!cancelled) {
            toast({
              title: "Dispute not found",
              description: "This dispute link is invalid or no longer available.",
              variant: "destructive",
            });
            router.replace("/invoices", { scroll: false });
          }
          return;
        }

        const invoiceId = d.invoiceId != null ? String(d.invoiceId) : "";
        const poId = d.poId != null ? String(d.poId) : "";

        let inv: Invoice | null =
          invoices.find(
            (i) =>
              (invoiceId && i.id === invoiceId) ||
              (poId && i.poId === poId && i.status?.toUpperCase() === "DISPUTED")
          ) || null;

        if (!inv && (invoiceId || poId)) {
          const vendorMap = await getCompanyNameMap().catch(() => new Map<string, string>());
          const mapOne = (row: any): Invoice => normalizeInvoice(row, vendorMap);
          if (invoiceId) {
            const byId = await invoiceApi.getById(invoiceId).catch(() => null);
            if (byId) inv = mapOne(byId);
          }
          if (!inv && poId) {
            const list = await invoiceApi.getByPO(poId).catch(() => []);
            const hit =
              (list as any[]).find((row) => String(row.id || row.invoiceId) === invoiceId) ||
              (list as any[]).find((row) => String(row.status || "").toUpperCase() === "DISPUTED") ||
              (list as any[])[0];
            if (hit) inv = mapOne(hit);
          }
        }

        if (cancelled) return;

        setResolveDisputeId(String(d.disputeId || d.id || disputeId));
        setResolveDisputeDesc(d.description || "");
        if (inv) {
          const docs = await invoiceApi.listDocuments(inv.id).catch(() => []);
          const evidenceIds = String(d.evidenceDocumentIds || "")
            .split(",")
            .map((s: string) => s.trim())
            .filter(Boolean);
          setResolveEvidenceDocs(
            (docs as any[]).filter(
              (doc) =>
                doc.documentType === "DISPUTE_EVIDENCE" ||
                evidenceIds.includes(String(doc.documentId))
            )
          );
          setResolveInvoice(inv);
          setResolveOpen(true);
        } else {
          toast({
            title: "Dispute found",
            description: "Linked invoice is not available on this account.",
            variant: "destructive",
          });
        }
        router.replace("/invoices", { scroll: false });
      } catch {
        if (!cancelled) router.replace("/invoices", { scroll: false });
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [searchParams, loading, invoices, router, toast]);

  async function handleInvoiceSourceFile(file: File | null) {
    setSubmitSourceFile(file);
    setEInvoiceWarnings([]);
    if (!file || !file.name.toLowerCase().endsWith(".xml")) return;

    try {
      setEInvoiceLoading(true);
      const draft = await invoiceApi.parseEInvoice(file);
      if (draft.vendorInvoiceNumber) setSubmitVendorInvoiceNumber(draft.vendorInvoiceNumber);
      if (draft.dueDate) setSubmitDueDate(draft.dueDate);
      if (draft.currency) setSubmitCurrency(draft.currency.toUpperCase());
      if (draft.invoiceAmount != null) setSubmitAmount(String(draft.invoiceAmount));
      if (draft.purchaseOrderReference) {
        const normalizeReference = (value: unknown) =>
          String(value || "").toLowerCase().replace(/[^a-z0-9]/g, "");
        const wanted = normalizeReference(draft.purchaseOrderReference);
        const match = availablePOs.find((po) =>
          normalizeReference(po.id) === wanted ||
          normalizeReference(po.poNumber) === wanted ||
          normalizeReference(po.poNumber).endsWith(wanted)
        );
        if (match) setSubmitPoId(match.id);
      }
      setSubmitLines((draft.lines || []).map((line) => ({
        itemCode: line.itemCode || "",
        description: line.description || "",
        quantity: line.quantity != null ? String(line.quantity) : "",
        unitPrice: line.unitPrice != null ? String(line.unitPrice) : "",
        taxAmount: line.taxAmount != null ? String(line.taxAmount) : "0",
      })));
      setEInvoiceWarnings(draft.validationWarnings || []);
      toast({
        title: `${draft.detectedStandard || "XML"} invoice imported`,
        description: "Review the extracted header, PO, totals, and lines before submitting.",
      });
    } catch (error) {
      setSubmitSourceFile(null);
      toast({
        title: "Could not import e-invoice",
        description: error instanceof Error ? error.message : "The XML is invalid or unsupported.",
        variant: "destructive",
      });
    } finally {
      setEInvoiceLoading(false);
    }
  }

  async function uploadInvoiceDocument() {
    if (!detailInvoice || !documentFile) return;
    try {
      setDocumentLoading(true);
      await invoiceApi.uploadDocument(detailInvoice.id, documentFile, documentType);
      setInvoiceDocuments(await invoiceApi.listDocuments(detailInvoice.id));
      setDocumentFile(null);
      loadAuditHistory(detailInvoice.id);
      toast({ title: "Evidence attached", description: "The document is now linked to the invoice audit trail." });
    } catch (error) {
      toast({
        title: "Upload failed",
        description: error instanceof Error ? error.message : "Could not attach this document.",
        variant: "destructive",
      });
    } finally {
      setDocumentLoading(false);
    }
  }

  async function downloadInvoiceDocument(document: any) {
    if (!detailInvoice) return;
    try {
      await invoiceApi.downloadDocument(detailInvoice.id, document.documentId, document.filename);
    } catch (error) {
      toast({
        title: "Download failed",
        description: error instanceof Error ? error.message : "Could not download this document.",
        variant: "destructive",
      });
    }
  }

  async function handleSubmitInvoice() {
    if (!submitPoId || !submitAmount) {
      toast({ title: "Error", description: "Please fill in all required fields", variant: "destructive" });
      return;
    }
    const lines = submitLines
      .filter((line) => line.itemCode.trim() || line.quantity || line.unitPrice || line.taxAmount)
      .map((line) => ({
        itemCode: line.itemCode.trim(),
        description: line.description.trim() || undefined,
        quantity: Number(line.quantity),
        unitPrice: Number(line.unitPrice),
        taxAmount: Number(line.taxAmount || 0),
      }));
    if (lines.some((line) => !line.itemCode || !Number.isFinite(line.quantity) || line.quantity <= 0 || !Number.isFinite(line.unitPrice) || line.unitPrice <= 0)) {
      toast({ title: "Check invoice lines", description: "Each line needs an item code, positive quantity, and unit price.", variant: "destructive" });
      return;
    }
    if (lines.length) {
      const lineTotal = lines.reduce((sum, line) => sum + line.quantity * line.unitPrice + line.taxAmount, 0);
      if (Math.abs(lineTotal - parseFloat(submitAmount)) > 0.005) {
        toast({ title: "Total does not match", description: `Invoice total must equal line total (${formatMoney(lineTotal)}).`, variant: "destructive" });
        return;
      }
    }
    try {
      setSubmitLoading(true);
      const po = availablePOs.find((p) => p.id === submitPoId);
      const created: any = await invoiceApi.create({
        poId: parseInt(submitPoId),
        invoiceAmount: parseFloat(submitAmount),
        vendorId: po?.vendorId ? parseInt(po.vendorId) : parseInt(user?.id || user?.userId || "0"),
        vendorInvoiceNumber: submitVendorInvoiceNumber.trim() || undefined,
        dueDate: submitDueDate || undefined,
        currency: submitCurrency.trim().toUpperCase() || undefined,
        lines: lines.length ? lines : undefined,
      });
      const createdId = created?.invoiceId || created?.id;
      let evidenceAttached = false;
      let evidenceUploadFailed = false;
      if (submitSourceFile && createdId) {
        try {
          await invoiceApi.uploadDocument(
            createdId,
            submitSourceFile,
            submitSourceFile.name.toLowerCase().endsWith(".xml") ? "E_INVOICE_XML" : "SUPPLIER_INVOICE"
          );
          evidenceAttached = true;
        } catch {
          evidenceUploadFailed = true;
        }
      }
      toast({
        title: evidenceUploadFailed ? "Invoice submitted; attachment needs attention" : "Invoice Submitted",
        description: evidenceUploadFailed
          ? "The invoice was created, but its source file could not be attached. Open the invoice and upload it again."
          : evidenceAttached
          ? "The invoice and original supplier document were submitted for review."
          : "Your invoice has been submitted for review.",
        variant: evidenceUploadFailed ? "destructive" : undefined,
      });
      setSubmitOpen(false);
      setSubmitPoId("");
      setSubmitAmount("");
      setSubmitVendorInvoiceNumber("");
      setSubmitDueDate("");
      setSubmitCurrency("USD");
      setSubmitLines([]);
      setSubmitSourceFile(null);
      setEInvoiceWarnings([]);
      loadInvoices(currentPage);
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to submit invoice",
        variant: "destructive",
      });
    } finally {
      setSubmitLoading(false);
    }
  }

  async function openMatchDialog(invoice: Invoice) {
    setMatchInvoice(invoice);
    setMatchDeliveryId("");
    setMatchPoAmount(String(invoice.invoiceAmount));
    setMatchPoQuantity("");
    setMatchResult(null);
    setPoDeliveries([]);
    setMatchOpen(true);
    try {
      const [delivs, po] = await Promise.all([
        deliveryApi.getByPO(invoice.poId).catch(() => []),
        poApi.getById(invoice.poId).catch(() => null),
      ]);
      const deliveries = delivs as any[];
      setPoDeliveries(deliveries);
      if (po?.totalAmount != null) {
        setMatchPoAmount(String(po.totalAmount));
      }
      const qtyFromPo = po?.expectedQuantity ?? po?.quantity;
      if (qtyFromPo != null) {
        setMatchPoQuantity(String(qtyFromPo));
      } else if (deliveries.length === 1) {
        const d = deliveries[0];
        setMatchDeliveryId(String(d.deliveryId || d.id));
        const qty = d.quantityDelivered ?? d.quantity;
        if (qty != null) setMatchPoQuantity(String(qty));
      }
    } catch {
      setPoDeliveries([]);
    }
  }

  function handleMatchDeliverySelect(deliveryId: string) {
    setMatchDeliveryId(deliveryId);
    const delivery = poDeliveries.find((d: any) => String(d.deliveryId || d.id) === deliveryId);
    const qty = delivery?.quantityDelivered ?? delivery?.quantity;
    if (qty != null) setMatchPoQuantity(String(qty));
  }

  async function handleThreeWayMatch() {
    if (!matchInvoice || !matchDeliveryId || !matchPoAmount || !matchPoQuantity) {
      toast({ title: "Error", description: "Please fill in all fields", variant: "destructive" });
      return;
    }
    try {
      setMatchLoading(true);
      const result = await threeWayMatchApi.validate(
        parseInt(matchInvoice.poId),
        parseInt(matchDeliveryId),
        parseInt(matchInvoice.id),
        parseFloat(matchPoAmount),
        parseInt(matchPoQuantity)
      );
      setMatchResult(result);
      loadInvoices(currentPage);
      if (result.status === "MATCHED") {
        toast({ title: "3-Way Match Passed", description: "All values match. Invoice approved." });
      } else {
        toast({
          title: "Mismatch Detected",
          description: result.mismatchReason || "Values do not match.",
          variant: "destructive",
        });
      }
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Validation failed",
        variant: "destructive",
      });
    } finally {
      setMatchLoading(false);
    }
  }

  async function handleDispute() {
    if (!disputeInvoice || !disputeReason.trim()) {
      toast({ title: "Error", description: "Please provide a reason", variant: "destructive" });
      return;
    }
    try {
      setDisputeLoading(true);
      let evidenceIds: number[] | undefined;
      if (disputeEvidenceFile) {
        const uploaded = await invoiceApi.uploadDocument(disputeInvoice.id, disputeEvidenceFile, "DISPUTE_EVIDENCE");
        if (uploaded?.documentId) evidenceIds = [uploaded.documentId];
      }
      await invoiceApi.dispute(disputeInvoice.id, disputeReason, evidenceIds);
      toast({ title: "Dispute Raised", description: "The invoice has been flagged for dispute." });
      setDisputeOpen(false);
      setDisputeReason("");
      setDisputeEvidenceFile(null);
      loadInvoices(currentPage);
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to raise dispute",
        variant: "destructive",
      });
    } finally {
      setDisputeLoading(false);
    }
  }

  async function openResolveDialog(invoice: Invoice) {
    setResolveInvoice(invoice);
    setResolveResolution("");
    setResolveDisputeId(null);
    setResolveDisputeDesc("");
    setResolveEvidenceDocs([]);
    setResolveOpen(true);
    try {
      const [all, docs] = await Promise.all([
        disputeApi.getAll().catch(() => []),
        invoiceApi.listDocuments(invoice.id).catch(() => []),
      ]);
      const match = (all as any[]).find(
        (d: any) =>
          String(d.invoiceId) === String(invoice.id) &&
          d.status?.toUpperCase() !== "RESOLVED"
      );
      if (match) {
        setResolveDisputeId(String(match.disputeId || match.id));
        setResolveDisputeDesc(match.description || "");
      }
      const evidenceIds = String(match?.evidenceDocumentIds || "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);
      const disputeEvidence = (docs as any[]).filter(
        (d) =>
          d.documentType === "DISPUTE_EVIDENCE" ||
          evidenceIds.includes(String(d.documentId))
      );
      setResolveEvidenceDocs(disputeEvidence);
    } catch { /* dispute record not critical to open dialog */ }
  }

  async function handleResolveDispute() {
    if (!resolveInvoice || !resolveResolution.trim()) {
      toast({ title: "Error", description: "Please provide a resolution", variant: "destructive" });
      return;
    }
    if (!resolveDisputeId) {
      toast({ title: "Error", description: "Dispute record not found for this invoice", variant: "destructive" });
      return;
    }
    try {
      setResolveLoading(true);
      await disputeApi.resolve(resolveDisputeId, { resolution: resolveResolution, outcome: resolveOutcome });
      toast({ title: "Dispute Resolved", description: "The dispute has been marked as resolved." });
      setResolveOpen(false);
      setResolveResolution("");
      loadInvoices(currentPage);
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to resolve dispute",
        variant: "destructive",
      });
    } finally {
      setResolveLoading(false);
    }
  }

  async function openPaymentDialog(invoice: Invoice) {
    setPaymentInvoice(invoice);
    try {
      const rows = await invoiceApi.listAdjustments(invoice.id);
      const pending = (Array.isArray(rows) ? rows : []).some((a: any) => (a.status || "PENDING") === "PENDING");
      setPaymentPendingAdjustments(pending);
    } catch {
      setPaymentPendingAdjustments(false);
    }
  }

  async function handleMarkPaid(invoice: Invoice) {
    try {
      await invoiceApi.markPaid(invoice.id);
      toast({ title: "Payment Recorded", description: `${invoice.invoiceNumber} marked as paid.` });
      loadInvoices(currentPage);
      if (detailInvoice?.id === invoice.id) {
        setDetailInvoice({ ...invoice, status: "Paid", amountPaid: invoice.invoiceAmount, openBalance: 0 });
        loadPaymentHistory(invoice.id);
      }
    } catch (err) {
      toast({
        title: "Error",
        description: err instanceof Error ? err.message : "Failed to mark invoice as paid",
        variant: "destructive",
      });
    }
  }

  async function loadPaymentHistory(invoiceId: string) {
    try {
      const rows = await invoiceApi.listPayments(invoiceId);
      setPaymentHistory(Array.isArray(rows) ? rows : []);
    } catch {
      setPaymentHistory([]);
    }
  }

  async function loadAuditHistory(invoiceId: string) {
    try {
      const rows = await invoiceApi.getAudit(invoiceId);
      setAuditHistory(Array.isArray(rows) ? rows : []);
    } catch {
      setAuditHistory([]);
    }
  }

  async function loadAdjustments(invoiceId: string) {
    try { const rows = await invoiceApi.listAdjustments(invoiceId); setAdjustments(Array.isArray(rows) ? rows : []); }
    catch { setAdjustments([]); }
  }

  async function createAdjustment() {
    if (!detailInvoice || !adjustmentReference.trim() || !adjustmentReason.trim() || Number(adjustmentAmount) <= 0) return;
    try {
      setAdjustmentLoading(true);
      await invoiceApi.createAdjustment(detailInvoice.id, { type: adjustmentType, amount: Number(adjustmentAmount), reference: adjustmentReference.trim(), reason: adjustmentReason.trim() });
      toast({ title: `${adjustmentType === "CREDIT" ? "Credit" : "Debit"} note submitted`, description: "Pending finance approval before the balance changes." });
      setAdjustmentOpen(false); setAdjustmentAmount(""); setAdjustmentReference(""); setAdjustmentReason("");
      loadAdjustments(detailInvoice.id); loadAuditHistory(detailInvoice.id); loadInvoices(currentPage);
    } catch (error) { toast({ title: "Adjustment failed", description: error instanceof Error ? error.message : "Could not apply adjustment.", variant: "destructive" }); }
    finally { setAdjustmentLoading(false); }
  }

  async function approveAdjustment(adjustmentId: string | number) {
    if (!detailInvoice) return;
    try {
      await invoiceApi.approveAdjustment(detailInvoice.id, adjustmentId);
      toast({ title: "Adjustment approved", description: "Open balance updated." });
      loadAdjustments(detailInvoice.id);
      const refreshed = await invoiceApi.getById(detailInvoice.id);
      setDetailInvoice(normalizeInvoice(refreshed));
      loadInvoices(currentPage);
    } catch (error) {
      toast({ title: "Approval failed", description: error instanceof Error ? error.message : "Could not approve.", variant: "destructive" });
    }
  }

  async function rejectAdjustment(adjustmentId: string | number) {
    if (!detailInvoice) return;
    try {
      await invoiceApi.rejectAdjustment(detailInvoice.id, adjustmentId);
      toast({ title: "Adjustment rejected" });
      loadAdjustments(detailInvoice.id);
    } catch (error) {
      toast({ title: "Reject failed", description: error instanceof Error ? error.message : "Could not reject.", variant: "destructive" });
    }
  }

  async function submitCorrection() {
    if (!detailInvoice || !correctionReason.trim() || Number(correctionAmount) <= 0) return;
    try {
      setCorrectionLoading(true);
      let documentId: number | undefined;
      if (correctionFile) {
        const docType = correctionFile.name.toLowerCase().endsWith(".xml") ? "E_INVOICE_XML" : "SUPPLIER_INVOICE";
        const uploaded = await invoiceApi.uploadDocument(detailInvoice.id, correctionFile, docType);
        documentId = uploaded?.documentId;
      }
      await invoiceApi.submitCorrection(detailInvoice.id, {
        correctedAmount: Number(correctionAmount),
        vendorInvoiceNumber: correctionVendorNumber.trim() || undefined,
        reason: correctionReason.trim(),
        documentId,
      });
      toast({ title: "Corrected invoice submitted", description: "Invoice returned to Pending for re-validation." });
      setCorrectionOpen(false);
      setCorrectionAmount("");
      setCorrectionVendorNumber("");
      setCorrectionReason("");
      setCorrectionFile(null);
      loadInvoices(currentPage);
      const refreshed = await invoiceApi.getById(detailInvoice.id);
      setDetailInvoice(normalizeInvoice(refreshed));
    } catch (error) {
      toast({ title: "Correction failed", description: error instanceof Error ? error.message : "Could not submit correction.", variant: "destructive" });
    } finally {
      setCorrectionLoading(false);
    }
  }

  const pendingAdjustments = adjustments.filter((a) => (a.status || "PENDING") === "PENDING");

  async function togglePaymentHold() {
    if (!detailInvoice) return;
    try {
      if (detailInvoice.paymentHold) await invoiceApi.releasePaymentHold(detailInvoice.id);
      else { if (!holdReason.trim()) { toast({ title: "Hold reason required", variant: "destructive" }); return; } await invoiceApi.placePaymentHold(detailInvoice.id, holdReason.trim()); }
      const refreshed = await invoiceApi.getById(detailInvoice.id); setDetailInvoice(normalizeInvoice(refreshed)); loadAuditHistory(detailInvoice.id); setHoldReason("");
    } catch (error) { toast({ title: "Could not update payment hold", description: error instanceof Error ? error.message : "Try again.", variant: "destructive" }); }
  }

  async function openApprovalQueue() {
    setApprovalQueueOpen(true);
    setApprovalLoading(true);
    try {
      const rows = await invoiceApi.getApprovalQueue();
      setApprovalQueue((rows as any[]).map((row) => normalizeInvoice(row)));
    } catch (error) {
      toast({ title: "Could not load approvals", description: error instanceof Error ? error.message : "Try again shortly.", variant: "destructive" });
    } finally {
      setApprovalLoading(false);
    }
  }

  async function submitApprovalDecision() {
    if (!approvalTarget || !approvalAction || !approvalComment.trim()) return;
    try {
      setApprovalLoading(true);
      if (approvalAction === "approve") await invoiceApi.approve(approvalTarget.id, approvalComment.trim());
      else await invoiceApi.reject(approvalTarget.id, approvalComment.trim());
      toast({ title: approvalAction === "approve" ? "Invoice approved" : "Invoice rejected", description: approvalTarget.invoiceNumber });
      setApprovalTarget(null); setApprovalAction(null); setApprovalComment("");
      await openApprovalQueue();
      loadInvoices(currentPage);
    } catch (error) {
      toast({ title: "Approval action failed", description: error instanceof Error ? error.message : "Could not update the invoice.", variant: "destructive" });
    } finally { setApprovalLoading(false); }
  }

  async function openPaymentBatches() {
    setBatchOpen(true); setBatchLoading(true);
    try { setPaymentBatches(await paymentBatchApi.list()); }
    catch (error) { toast({ title: "Could not load payment batches", description: error instanceof Error ? error.message : "Try again shortly.", variant: "destructive" }); }
    finally { setBatchLoading(false); }
  }

  async function createPaymentBatch() {
    if (!selectedBatchInvoices.length) {
      toast({ title: "Select invoices", description: "Choose at least one cleared invoice for the payment run.", variant: "destructive" }); return;
    }
    try {
      setBatchLoading(true);
      await paymentBatchApi.create({ invoiceIds: selectedBatchInvoices.map(Number), scheduledPaymentDate: batchDate, notes: batchNotes.trim() || undefined });
      toast({ title: "Payment batch created", description: "Review and approve the batch before execution." });
      setSelectedBatchInvoices([]); setBatchNotes("");
      setPaymentBatches(await paymentBatchApi.list());
    } catch (error) { toast({ title: "Could not create batch", description: error instanceof Error ? error.message : "Review the selected invoices.", variant: "destructive" }); }
    finally { setBatchLoading(false); }
  }

  async function changeBatchStatus(batch: any, action: "approve" | "execute") {
    try {
      setBatchLoading(true);
      if (action === "approve") await paymentBatchApi.approve(batch.paymentBatchId || batch.id);
      else await paymentBatchApi.execute(batch.paymentBatchId || batch.id);
      toast({ title: action === "approve" ? "Payment batch approved" : "Payment batch executed", description: batch.batchNumber || "Payment batch updated." });
      setPaymentBatches(await paymentBatchApi.list()); loadInvoices(currentPage);
    } catch (error) { toast({ title: "Batch action failed", description: error instanceof Error ? error.message : "Could not update the batch.", variant: "destructive" }); }
    finally { setBatchLoading(false); }
  }

  const stats = {
    total: invoices.length,
    pending: invoices.filter((i) => invoiceStatusKey(i.status) === "PENDING").length,
    approved: invoices.filter((i) => ["APPROVED", "VALIDATED", "PARTIALLY_PAID"].includes(invoiceStatusKey(i.status))).length,
    paid: invoices.filter((i) => invoiceStatusKey(i.status) === "PAID").length,
    disputed: invoices.filter((i) => invoiceStatusKey(i.status) === "DISPUTED" || i.discrepancyFlag).length,
  };
  const openApValue = invoices
    .filter((i) => canRecordPaymentOn(i.status))
    .reduce((s, i) => s + (i.openBalance ?? Math.max(0, i.invoiceAmount - (i.amountPaid || 0))), 0);
  const overdueValue = invoices
    .filter((i) => {
      if (!i.dueDate || !canRecordPaymentOn(i.status)) return false;
      return new Date(i.dueDate) < new Date(new Date().toDateString());
    })
    .reduce((s, i) => s + (i.openBalance ?? Math.max(0, i.invoiceAmount - (i.amountPaid || 0))), 0);

  return (
    <RequireAccess permission="invoices:read">
      <DashboardLayout>
        <div className="space-y-4">
          <ProcurementPipelineBanner activeStep="invoice" />
          {awaitingPoId && (
            <div className="rounded-md border border-amber-200 bg-amber-50 px-3 py-2 flex flex-wrap items-center justify-between gap-2">
              <p className="text-[11px] text-amber-800">
                No invoice yet for{" "}
                <span className="font-medium font-mono">
                  {awaitingPoLabel || formatPoRef(awaitingPoId)}
                </span>
                . Waiting on the vendor to submit.
              </p>
              <div className="flex items-center gap-2">
                <Link
                  href={`/deliveries?poId=${awaitingPoId}`}
                  className="text-[11px] font-medium text-amber-700 hover:underline"
                >
                  View deliveries
                </Link>
                <Button
                  variant="ghost"
                  size="sm"
                  className="h-7 text-[11px]"
                  onClick={() => {
                    setAwaitingPoId(null);
                    setAwaitingPoLabel("");
                  }}
                >
                  Dismiss
                </Button>
              </div>
            </div>
          )}
          {/* Header */}
          <div className="flex items-center justify-between">
            <div>
              <h1 className="text-xl font-semibold text-gray-900">Invoices</h1>
              <p className="text-xs text-gray-500 mt-0.5">
                {isVendor ? "Submit and track your invoices" : "Review, validate, and manage invoices"}
              </p>
            </div>
            <div className="flex items-center gap-2">
              {canApproveInvoice && !isVendor && (
                <Button size="sm" variant="outline" className="text-xs h-8" onClick={openApprovalQueue}>
                  <UserCheck className="mr-1.5 h-3.5 w-3.5" /> Approval queue
                </Button>
              )}
              {canManagePayments && !isVendor && (
                <Button size="sm" variant="outline" className="text-xs h-8" onClick={openPaymentBatches}>
                  <Layers3 className="mr-1.5 h-3.5 w-3.5" /> Payment batches
                </Button>
              )}
              {canSubmitInvoice && (
                <Button size="sm" className="text-xs h-8" onClick={() => setSubmitOpen(true)}>
                  <Plus className="mr-1.5 h-3.5 w-3.5" /> Submit Invoice
                </Button>
              )}
            </div>
          </div>

          {/* Stats */}
          {(() => {
            const totalValue = invoices.reduce((s,i) => s + i.invoiceAmount, 0);
            const pendingValue = invoices.filter(i => i.status?.toUpperCase() === "PENDING").reduce((s,i) => s + i.invoiceAmount, 0);
            return (
              <div className="grid grid-cols-2 md:grid-cols-4 divide-x divide-gray-200 border border-gray-200 rounded">
                {[
                  { label: "Total Invoices", value: stats.total, sub: `${formatMoney(totalValue)} total`, icon: Receipt },
                  { label: "Open AP", value: formatMoney(openApValue), sub: overdueValue > 0 ? `${formatMoney(overdueValue)} overdue` : "No overdue", icon: Clock },
                  { label: "Awaiting Review", value: stats.pending, sub: pendingValue > 0 ? `${formatMoney(pendingValue)} pending` : "None pending", icon: CheckCircle },
                  { label: "Disputed", value: stats.disputed, sub: stats.disputed > 0 ? "Needs resolution" : "No disputes", icon: AlertTriangle },
                ].map(({ label, value, sub, icon: Icon }) => (
                  <div key={label} className="px-4 py-3 flex items-center gap-3">
                    <Icon className="h-4 w-4 text-gray-400 shrink-0" />
                    <div className="min-w-0">
                      <p className="text-[10px] font-medium text-gray-400 uppercase tracking-wide">{label}</p>
                      {loading ? <div className="h-5 w-10 bg-gray-100 rounded animate-pulse mt-0.5" /> : <p className="text-xl font-semibold text-gray-900 mt-0.5">{value}</p>}
                      {!loading && sub && <p className="text-[10px] text-gray-400 mt-0.5">{sub}</p>}
                    </div>
                  </div>
                ))}
              </div>
            );
          })()}

          {/* Table */}
          <div className="border border-gray-200 rounded overflow-hidden">
            <div className="flex flex-row items-center justify-between py-3 px-4 border-b border-gray-100">
              <p className="text-sm font-medium text-gray-700">Invoice List</p>
              <div className="flex gap-2">
                <div className="relative">
                  <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-gray-400" />
                  <Input
                    type="search"
                    placeholder="Search invoices..."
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
                    <SelectItem value="PENDING">Pending</SelectItem>
                    <SelectItem value="PENDING_APPROVAL">Pending Approval</SelectItem>
                    <SelectItem value="APPROVED">Approved</SelectItem>
                    <SelectItem value="PARTIALLY_PAID">Partially Paid</SelectItem>
                    <SelectItem value="PAID">Paid</SelectItem>
                    <SelectItem value="VALIDATED">Validated</SelectItem>
                    <SelectItem value="DISPUTED">Disputed</SelectItem>
                    <SelectItem value="AWAITING_CORRECTION">Awaiting Correction</SelectItem>
                  </SelectContent>
                </Select>
              </div>
            </div>
            <div>
              {loading ? (
                <div className="flex items-center justify-center py-12">
                  <Loader2 className="h-5 w-5 animate-spin text-gray-400" />
                </div>
              ) : (
                <Table>
                  <TableHeader>
                    <TableRow className="border-b border-gray-100 hover:bg-transparent">
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Invoice #</TableHead>
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">PO Reference</TableHead>
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Vendor</TableHead>
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Amount</TableHead>
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Status</TableHead>
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Date</TableHead>
                      <TableHead className="text-[10px] font-semibold text-gray-400 uppercase tracking-wide py-2">Actions</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {filteredInvoices.length === 0 ? (
                      <TableRow>
                        <TableCell colSpan={7} className="text-center py-10 text-gray-500 text-xs">
                          {searchQuery ? "No invoices match your search." : "No invoices found."}
                        </TableCell>
                      </TableRow>
                    ) : (
                      filteredInvoices.map((inv) => (
                        <TableRow key={inv.id} className="border-b border-gray-50 hover:bg-gray-50/50 cursor-pointer" onClick={() => { setDetailInvoice(inv); loadPaymentHistory(inv.id); loadAuditHistory(inv.id); }}>
                          <TableCell className="text-xs font-medium py-2.5">
                            <div className="flex items-center gap-1.5">
                              <FileText className="h-3.5 w-3.5 text-gray-400" />
                              {inv.invoiceNumber}
                            </div>
                          </TableCell>
                          <TableCell className="text-xs py-2.5 text-gray-600">{inv.poNumber}</TableCell>
                          <TableCell className="text-xs py-2.5 text-gray-600">{inv.companyName}</TableCell>
                          <TableCell className="text-xs font-medium py-2.5">
                            <div>
                              {formatMoney(inv.invoiceAmount)}
                              {canRecordPaymentOn(inv.status) && (inv.openBalance ?? 0) < inv.invoiceAmount && (
                                <p className="text-[10px] text-gray-400 font-normal">
                                  Open {formatMoney(inv.openBalance)}
                                </p>
                              )}
                            </div>
                          </TableCell>
                          <TableCell className="py-2.5">
                            <div className="flex items-center gap-1.5">
                              <StatusChip
                                status={inv.discrepancyFlag ? "DISCREPANCY" : inv.status}
                              />
                            </div>
                          </TableCell>
                          <TableCell className="text-xs text-gray-500 py-2.5">
                            {inv.createdAt ? new Date(inv.createdAt).toLocaleDateString() : "—"}
                          </TableCell>
                          <TableCell className="py-2.5" onClick={(e) => e.stopPropagation()}>
                            <div className="flex gap-1.5">
                              {canValidate && inv.status?.toUpperCase() === "PENDING" && (
                                <Button
                                  size="sm"
                                  variant="outline"
                                  className="h-7 text-xs px-2"
                                  onClick={() => openMatchDialog(inv)}
                                  title="Run 3-Way Match"
                                >
                                  <Scale className="h-3 w-3 mr-1" />
                                  Validate
                                </Button>
                              )}
                              {canApproveInvoice && invoiceStatusKey(inv.status) === "PENDING_APPROVAL" && (
                                <Button size="sm" variant="outline" className="h-7 text-xs px-2 text-blue-700 border-blue-200 hover:bg-blue-50" onClick={() => { setApprovalTarget(inv); setApprovalAction("approve"); setApprovalComment(""); }}>
                                  <UserCheck className="h-3 w-3 mr-1" /> Review
                                </Button>
                              )}
                              {canDispute && !["APPROVED", "VALIDATED", "DISPUTED"].includes(inv.status?.toUpperCase()) && (
                                <Button
                                  size="sm"
                                  variant="outline"
                                  className="h-7 text-xs px-2 text-red-600 border-red-200 hover:bg-red-50"
                                  onClick={() => { setDisputeInvoice(inv); setDisputeOpen(true); }}
                                  title="Raise Dispute"
                                >
                                  <MessageSquare className="h-3 w-3 mr-1" />
                                  Dispute
                                </Button>
                              )}
                              {canResolveDispute && inv.status?.toUpperCase() === "DISPUTED" && (
                                <Button
                                  size="sm"
                                  variant="outline"
                                  className="h-7 text-xs px-2 text-emerald-700 border-emerald-200 hover:bg-emerald-50"
                                  onClick={() => openResolveDialog(inv)}
                                  title="Resolve Dispute"
                                >
                                  <ShieldCheck className="h-3 w-3 mr-1" />
                                  Resolve
                                </Button>
                              )}
                              {canMarkPaid && canRecordPaymentOn(inv.status) && (
                                <Button
                                  size="sm"
                                  variant="outline"
                                  className="h-7 text-xs px-2 text-emerald-700 border-emerald-200 hover:bg-emerald-50"
                                  onClick={() => openPaymentDialog(inv)}
                                  title="Record payment"
                                >
                                  <CheckCircle className="h-3 w-3 mr-1" />
                                  Pay
                                </Button>
                              )}
                              {invoiceStatusKey(inv.status) === "PAID" && (
                                <span className="inline-flex items-center gap-1 text-[10px] text-blue-600">
                                  <CheckCircle className="h-3 w-3" /> Paid
                                </span>
                              )}
                              {canRecordPaymentOn(inv.status) && !canMarkPaid && (
                                <span className="inline-flex items-center gap-1 text-[10px] text-emerald-600">
                                  <CheckCircle className="h-3 w-3" /> Cleared
                                </span>
                              )}
                            </div>
                          </TableCell>
                        </TableRow>
                      ))
                    )}
                  </TableBody>
                </Table>
              )}
              {!isVendor && (
                <PaginationControls
                  page={currentPage}
                  totalPages={totalPages}
                  totalElements={totalElements}
                  size={PAGE_SIZE}
                  onPageChange={(p) => setCurrentPage(p)}
                  loading={loading}
                />
              )}
            </div>
          </div>
        </div>

        {/* Invoice Detail Dialog */}
        <Dialog
          open={!!detailInvoice}
          onOpenChange={(o) => {
            if (!o) {
              setDetailInvoice(null);
              setPaymentHistory([]);
              setAuditHistory([]);
            }
          }}
        >
          <DialogContent className="sm:max-w-[480px] rounded">
            <DialogHeader>
              <DialogTitle className="text-sm">{detailInvoice?.invoiceNumber}</DialogTitle>
              <DialogDescription className="text-xs">Invoice details</DialogDescription>
            </DialogHeader>
            {detailInvoice && (
              <div className="space-y-3 py-1 text-xs">
                <div className="grid grid-cols-2 gap-3">
                  <div><p className="text-gray-500">PO Reference</p><p className="font-medium mt-0.5">{detailInvoice.poNumber}</p></div>
                  <div><p className="text-gray-500">Vendor</p><p className="font-medium mt-0.5">{detailInvoice.companyName}</p></div>
                  <div><p className="text-gray-500">Amount</p><p className="font-semibold text-base mt-0.5">{formatMoney(detailInvoice.invoiceAmount, detailInvoice.currency)}</p></div>
                  <div><p className="text-gray-500">Open balance</p><p className="font-semibold text-base mt-0.5">{formatMoney(detailInvoice.openBalance ?? Math.max(0, detailInvoice.invoiceAmount - (detailInvoice.amountPaid || 0)), detailInvoice.currency)}</p></div>
                  <div><p className="text-gray-500">Status</p>
                    <StatusChip
                      status={detailInvoice.discrepancyFlag ? "DISCREPANCY" : detailInvoice.status}
                      className="mt-0.5"
                    />
                  </div>
                  <div><p className="text-gray-500">Due date</p>
                    <p className="font-medium mt-0.5">
                      {detailInvoice.dueDate ? new Date(detailInvoice.dueDate).toLocaleDateString() : "—"}
                      {detailInvoice.dueDate && canRecordPaymentOn(detailInvoice.status) && new Date(detailInvoice.dueDate) < new Date(new Date().toDateString()) && (
                        <span className="ml-1 text-[10px] text-red-600">Overdue</span>
                      )}
                    </p>
                  </div>
                  <div><p className="text-gray-500">Vendor invoice #</p><p className="font-medium mt-0.5">{detailInvoice.vendorInvoiceNumber || "—"}</p></div>
                  <div><p className="text-gray-500">Date</p><p className="font-medium mt-0.5">{detailInvoice.createdAt ? new Date(detailInvoice.createdAt).toLocaleDateString() : "—"}</p></div>
                  {invoiceStatusKey(detailInvoice.status) === "PENDING_APPROVAL" && (
                    <div className="col-span-2 rounded border border-amber-200 bg-amber-50 px-2.5 py-2 text-amber-900">
                      <p className="font-medium">Awaiting finance approval</p>
                      <p className="mt-0.5 text-[11px]">{detailInvoice.assignedApproverId ? `Assigned to user #${detailInvoice.assignedApproverId}` : "Unassigned approval queue"}{detailInvoice.approvalDueAt ? ` · due ${new Date(detailInvoice.approvalDueAt).toLocaleDateString()}` : ""}</p>
                    </div>
                  )}
                  {detailInvoice.discrepancyFlag && (
                    <div className="col-span-2"><span className="inline-flex items-center gap-1 text-[10px] text-red-600"><AlertTriangle className="h-3 w-3" />Discrepancy flagged on this invoice</span></div>
                  )}
                  {detailInvoice.paymentHold && <div className="col-span-2 text-[11px] text-red-700 bg-red-50 border border-red-200 rounded px-2 py-1.5">Payment hold: {detailInvoice.paymentHoldReason || "Finance review required"}</div>}
                </div>
                {paymentHistory.length > 0 && (
                  <div>
                    <p className="text-gray-500 mb-1">Payment history</p>
                    <div className="border rounded divide-y">
                      {paymentHistory.map((pay: any) => (
                        <div key={pay.paymentId || pay.id} className="px-2 py-1.5 flex justify-between gap-2">
                          <span>
                            {formatMoney(pay.amount)} · {pay.method || "OTHER"}
                            {pay.reference ? ` · ${pay.reference}` : ""}
                          </span>
                          <span className="text-gray-400">
                            {pay.paidAt ? new Date(pay.paidAt).toLocaleDateString() : "—"}
                          </span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
                {adjustments.length > 0 && (
                  <div>
                    <p className="text-gray-500 mb-1">Credit & debit notes</p>
                    <div className="border rounded divide-y">
                      {adjustments.map((adjustment: any) => (
                        <div key={adjustment.adjustmentId || adjustment.id} className="px-2 py-1.5 flex justify-between gap-2 items-start">
                          <div className="min-w-0">
                            <span>{adjustment.type} · {adjustment.reference} · {adjustment.reason}</span>
                            <p className="text-[10px] text-gray-500 mt-0.5">{adjustment.status || "PENDING"}</p>
                          </div>
                          <div className="flex items-center gap-2 shrink-0">
                            <span className={adjustment.type === "CREDIT" ? "text-emerald-700" : "text-amber-700"}>
                              {adjustment.type === "CREDIT" ? "−" : "+"}{formatMoney(adjustment.amount, detailInvoice.currency)}
                            </span>
                            {canApproveInvoice && (adjustment.status || "PENDING") === "PENDING" && (
                              <>
                                <Button variant="outline" size="sm" className="h-6 text-[10px] px-2" onClick={() => approveAdjustment(adjustment.adjustmentId || adjustment.id)}>Approve</Button>
                                <Button variant="ghost" size="sm" className="h-6 text-[10px] px-2" onClick={() => rejectAdjustment(adjustment.adjustmentId || adjustment.id)}>Reject</Button>
                              </>
                            )}
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                )}
                {pendingAdjustments.length > 0 && (
                  <p className="text-[11px] text-amber-800 bg-amber-50 border border-amber-200 rounded px-3 py-2">
                    {pendingAdjustments.length} credit/debit note(s) pending approval — payment is blocked until resolved.
                  </p>
                )}
                {detailInvoice.lines && detailInvoice.lines.length > 0 && (
                  <div><p className="text-gray-500 mb-1">Invoice lines</p><div className="border rounded divide-y">{detailInvoice.lines.map((line: any) => (
                    <div key={line.invoiceLineId || line.id || line.itemCode} className="px-2 py-1.5 flex justify-between gap-2"><span>{line.itemCode} · {line.quantity} × {formatMoney(line.unitPrice, detailInvoice.currency)}</span><span className="font-medium">{formatMoney(Number(line.lineAmount || 0) + Number(line.taxAmount || 0), detailInvoice.currency)}</span></div>
                  ))}</div></div>
                )}
                <div>
                  <p className="text-gray-500 mb-1 flex items-center gap-1"><FileText className="h-3 w-3" /> Documents & evidence</p>
                  <div className="border rounded">
                    {invoiceDocuments.length === 0 ? (
                      <p className="px-2 py-2 text-gray-500">No supplier documents or evidence attached.</p>
                    ) : (
                      <div className="divide-y">
                        {invoiceDocuments.map((document: any) => (
                          <div key={document.documentId} className="px-2 py-1.5 flex items-center justify-between gap-2">
                            <div className="min-w-0">
                              <p className="font-medium truncate">{document.filename}</p>
                              <p className="text-[10px] text-gray-500">
                                {String(document.documentType || "DOCUMENT").replaceAll("_", " ")}
                                {" · "}{Math.max(1, Math.ceil(Number(document.sizeBytes || 0) / 1024))} KB
                                {document.uploadedAt ? ` · ${new Date(document.uploadedAt).toLocaleString()}` : ""}
                              </p>
                            </div>
                            <Button type="button" variant="ghost" size="sm" className="h-7 px-2 shrink-0" onClick={() => downloadInvoiceDocument(document)}>
                              <Download className="h-3.5 w-3.5" />
                              <span className="sr-only">Download {document.filename}</span>
                            </Button>
                          </div>
                        ))}
                      </div>
                    )}
                    {(canSubmitInvoice || canApproveInvoice || canDispute) && (
                      <div className="border-t bg-gray-50 p-2 space-y-2">
                        <div className="grid grid-cols-[145px_1fr] gap-2">
                          <Select value={documentType} onValueChange={setDocumentType}>
                            <SelectTrigger className="h-8 text-xs"><SelectValue /></SelectTrigger>
                            <SelectContent>
                              <SelectItem value="SUPPORTING_DOCUMENT">Supporting document</SelectItem>
                              <SelectItem value="SUPPLIER_INVOICE">Supplier invoice</SelectItem>
                              <SelectItem value="DELIVERY_EVIDENCE">Delivery evidence</SelectItem>
                              <SelectItem value="DISPUTE_EVIDENCE">Dispute evidence</SelectItem>
                              <SelectItem value="CREDIT_NOTE">Credit note</SelectItem>
                              <SelectItem value="DEBIT_NOTE">Debit note</SelectItem>
                            </SelectContent>
                          </Select>
                          <Input
                            key={documentFile?.name || "empty-document"}
                            type="file"
                            accept=".pdf,.xml,.png,.jpg,.jpeg"
                            className="h-8 text-xs file:text-xs"
                            onChange={(event) => setDocumentFile(event.target.files?.[0] || null)}
                          />
                        </div>
                        <Button type="button" size="sm" variant="outline" className="h-7 w-full text-xs" disabled={!documentFile || documentLoading} onClick={uploadInvoiceDocument}>
                          {documentLoading ? <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" /> : <Upload className="mr-1.5 h-3.5 w-3.5" />}
                          Attach to invoice
                        </Button>
                      </div>
                    )}
                  </div>
                </div>
                {auditHistory.length > 0 && (
                  <div><p className="text-gray-500 mb-1 flex items-center gap-1"><History className="h-3 w-3" /> Audit history</p><div className="max-h-32 overflow-y-auto border rounded divide-y">{auditHistory.map((event: any) => (
                    <div key={event.id} className="px-2 py-1.5"><div className="flex justify-between gap-2"><span className="font-medium">{String(event.eventType || "EVENT").replaceAll("_", " ")}</span><span className="text-gray-400">{event.occurredAt ? new Date(event.occurredAt).toLocaleString() : ""}</span></div>{event.details && <p className="mt-0.5 text-gray-500">{event.details}</p>}</div>
                  ))}</div></div>
                )}
                {invoiceStatusKey(detailInvoice.status) === "PENDING" && canValidate && (
                  <WorkflowNextStep
                    message="Corrected or new invoice ready — run 3-way match before approval."
                    onClick={() => openMatchDialog(detailInvoice)}
                    linkLabel="Validate / 3-way match"
                    variant="amber"
                  />
                )}
                {canMarkPaid && canRecordPaymentOn(detailInvoice.status) && pendingAdjustments.length === 0 && (
                  <WorkflowNextStep
                    message="Invoice cleared — record payment against the open balance."
                    onClick={() => openPaymentDialog(detailInvoice)}
                    linkLabel="Record payment"
                    variant="amber"
                  />
                )}
                {invoiceStatusKey(detailInvoice.status) === "AWAITING_CORRECTION" && canSubmitInvoice && (
                  <WorkflowNextStep
                    message="Supplier must submit a corrected invoice before re-validation."
                    onClick={() => {
                      setCorrectionAmount(String(detailInvoice.invoiceAmount || ""));
                      setCorrectionVendorNumber(detailInvoice.vendorInvoiceNumber || "");
                      setCorrectionOpen(true);
                    }}
                    linkLabel="Submit corrected invoice"
                    variant="amber"
                  />
                )}
                {canApproveInvoice && invoiceStatusKey(detailInvoice.status) === "PENDING_APPROVAL" && (
                  <WorkflowNextStep message="Match completed — record an approval decision before payment." onClick={() => { setApprovalTarget(detailInvoice); setApprovalAction("approve"); setApprovalComment(""); }} linkLabel="Review invoice" variant="amber" />
                )}
                {canApproveInvoice && canRecordPaymentOn(detailInvoice.status) && (
                  <Button variant="outline" size="sm" className="text-xs" onClick={() => { setAdjustmentType("CREDIT"); setAdjustmentOpen(true); }}>Add credit / debit note</Button>
                )}
                {canApproveInvoice && canRecordPaymentOn(detailInvoice.status) && <div className="flex gap-2"><Input className="h-8 text-xs" placeholder="Reason for payment hold" value={holdReason} onChange={(e) => setHoldReason(e.target.value)} disabled={detailInvoice.paymentHold} /><Button variant="outline" size="sm" className="text-xs shrink-0" onClick={togglePaymentHold}>{detailInvoice.paymentHold ? "Release hold" : "Place hold"}</Button></div>}
                {invoiceStatusKey(detailInvoice.status) === "PAID" && (
                  <WorkflowNextStep
                    message="Payment recorded — confirm putaway / stock in warehouse ops."
                    href="/inventory/ops"
                    linkLabel="Warehouse ops"
                  />
                )}
              </div>
            )}
            <DialogFooter>
              <Button variant="outline" size="sm" onClick={() => { setDetailInvoice(null); setPaymentHistory([]); setAuditHistory([]); }}>Close</Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        <Dialog open={adjustmentOpen} onOpenChange={setAdjustmentOpen}>
          <DialogContent className="sm:max-w-[440px] rounded"><DialogHeader><DialogTitle>Submit credit / debit note</DialogTitle><DialogDescription>Creates a pending adjustment. Finance must approve before the open balance changes.</DialogDescription></DialogHeader>
            <div className="space-y-3 py-2"><div className="space-y-1.5"><Label className="text-xs">Type</Label><Select value={adjustmentType} onValueChange={(value) => setAdjustmentType(value as "CREDIT" | "DEBIT")}><SelectTrigger className="h-8 text-xs"><SelectValue /></SelectTrigger><SelectContent><SelectItem value="CREDIT">Credit note</SelectItem><SelectItem value="DEBIT">Debit note</SelectItem></SelectContent></Select></div><div className="space-y-1.5"><Label className="text-xs">Amount *</Label><Input type="number" min="0.01" step="0.01" className="h-8 text-xs" value={adjustmentAmount} onChange={(e) => setAdjustmentAmount(e.target.value)} /></div><div className="space-y-1.5"><Label className="text-xs">Supplier reference *</Label><Input className="h-8 text-xs" value={adjustmentReference} onChange={(e) => setAdjustmentReference(e.target.value)} /></div><div className="space-y-1.5"><Label className="text-xs">Reason *</Label><Textarea className="text-xs resize-none" rows={3} value={adjustmentReason} onChange={(e) => setAdjustmentReason(e.target.value)} /></div></div>
            <DialogFooter><Button variant="outline" size="sm" onClick={() => setAdjustmentOpen(false)}>Cancel</Button><Button size="sm" disabled={adjustmentLoading || !adjustmentReference.trim() || !adjustmentReason.trim() || Number(adjustmentAmount) <= 0} onClick={createAdjustment}>{adjustmentLoading && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}Submit for approval</Button></DialogFooter></DialogContent>
        </Dialog>

        <Dialog open={correctionOpen} onOpenChange={setCorrectionOpen}>
          <DialogContent className="sm:max-w-[480px] rounded">
            <DialogHeader>
              <DialogTitle>Submit corrected invoice</DialogTitle>
              <DialogDescription>Provide the supplier&apos;s corrected amount and optional supporting document.</DialogDescription>
            </DialogHeader>
            <div className="space-y-3 py-2">
              <div className="space-y-1.5">
                <Label className="text-xs">Corrected amount *</Label>
                <Input type="number" min="0.01" step="0.01" className="h-8 text-xs" value={correctionAmount} onChange={(e) => setCorrectionAmount(e.target.value)} />
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Vendor invoice #</Label>
                <Input className="h-8 text-xs" value={correctionVendorNumber} onChange={(e) => setCorrectionVendorNumber(e.target.value)} />
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Reason *</Label>
                <Textarea className="text-xs resize-none" rows={3} value={correctionReason} onChange={(e) => setCorrectionReason(e.target.value)} />
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Corrected invoice file (PDF/XML)</Label>
                <Input type="file" accept=".pdf,.xml" className="h-8 text-xs file:text-xs" onChange={(e) => setCorrectionFile(e.target.files?.[0] || null)} />
              </div>
            </div>
            <DialogFooter>
              <Button variant="outline" size="sm" onClick={() => setCorrectionOpen(false)}>Cancel</Button>
              <Button size="sm" disabled={correctionLoading || !correctionReason.trim() || Number(correctionAmount) <= 0} onClick={submitCorrection}>
                {correctionLoading && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
                Submit correction
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        <RecordPaymentDialog
          open={!!paymentInvoice}
          onOpenChange={(o) => {
            if (!o) {
              setPaymentInvoice(null);
              setPaymentPendingAdjustments(false);
            }
          }}
          invoice={paymentInvoice}
          hasPendingAdjustments={paymentPendingAdjustments || (pendingAdjustments.length > 0 && paymentInvoice?.id === detailInvoice?.id)}
          onSuccess={() => {
            loadInvoices(currentPage);
            setPaymentPendingAdjustments(false);
            if (paymentInvoice) loadPaymentHistory(paymentInvoice.id);
            if (detailInvoice && paymentInvoice && detailInvoice.id === paymentInvoice.id) {
              invoiceApi.getById(detailInvoice.id).then((inv) => {
                setDetailInvoice(normalizeInvoice(inv));
              }).catch(() => {});
              loadAdjustments(detailInvoice.id);
            }
          }}
        />

        <Dialog open={approvalQueueOpen} onOpenChange={setApprovalQueueOpen}>
          <DialogContent className="sm:max-w-[680px] rounded">
            <DialogHeader><DialogTitle>Invoice approval queue</DialogTitle><DialogDescription>Matched invoices require a documented finance decision before payment.</DialogDescription></DialogHeader>
            <div className="max-h-[420px] overflow-y-auto space-y-2 py-1">
              {approvalLoading ? <div className="py-8 flex justify-center"><Loader2 className="h-5 w-5 animate-spin" /></div> : approvalQueue.length === 0 ? <p className="py-8 text-center text-xs text-gray-500">No invoices are waiting for approval.</p> : approvalQueue.map((inv) => (
                <div key={inv.id} className="rounded border p-3 flex flex-wrap items-center justify-between gap-2 text-xs">
                  <div><p className="font-medium">{inv.invoiceNumber} · {formatMoney(inv.invoiceAmount, inv.currency)}</p><p className="text-gray-500 mt-0.5">{inv.poNumber} · {inv.companyName || "Vendor"}{inv.approvalDueAt ? ` · due ${new Date(inv.approvalDueAt).toLocaleDateString()}` : ""}</p></div>
                  <div className="flex gap-2"><Button size="sm" variant="outline" className="h-7 text-xs" onClick={() => { setApprovalTarget(inv); setApprovalAction("reject"); setApprovalComment(""); }}>Reject</Button><Button size="sm" className="h-7 text-xs" onClick={() => { setApprovalTarget(inv); setApprovalAction("approve"); setApprovalComment(""); }}>Approve</Button></div>
                </div>
              ))}
            </div>
          </DialogContent>
        </Dialog>

        <Dialog open={!!approvalAction && !!approvalTarget} onOpenChange={(open) => { if (!open) { setApprovalTarget(null); setApprovalAction(null); setApprovalComment(""); } }}>
          <DialogContent className="sm:max-w-[440px] rounded">
            <DialogHeader><DialogTitle>{approvalAction === "approve" ? "Approve invoice" : "Reject invoice"}</DialogTitle><DialogDescription>{approvalTarget?.invoiceNumber} · {formatMoney(approvalTarget?.invoiceAmount || 0, approvalTarget?.currency)}</DialogDescription></DialogHeader>
            <div className="space-y-1.5 py-2"><Label className="text-xs">Decision comment *</Label><Textarea className="text-xs resize-none" rows={4} value={approvalComment} onChange={(e) => setApprovalComment(e.target.value)} placeholder={approvalAction === "approve" ? "Confirm the invoice is appropriate for payment..." : "Explain what must be corrected before resubmission..."} /></div>
            <DialogFooter><Button variant="outline" size="sm" onClick={() => { setApprovalTarget(null); setApprovalAction(null); }}>Cancel</Button><Button size="sm" variant={approvalAction === "reject" ? "destructive" : "default"} disabled={approvalLoading || !approvalComment.trim()} onClick={submitApprovalDecision}>{approvalLoading && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}{approvalAction === "approve" ? "Approve" : "Reject"}</Button></DialogFooter>
          </DialogContent>
        </Dialog>

        <Dialog open={batchOpen} onOpenChange={setBatchOpen}>
          <DialogContent className="sm:max-w-[720px] rounded">
            <DialogHeader><DialogTitle>Payment batches</DialogTitle><DialogDescription>Create a controlled payment run from cleared invoices, then approve and execute it.</DialogDescription></DialogHeader>
            <div className="space-y-3 py-1 text-xs">
              <div className="rounded border p-3"><p className="font-medium mb-2">New payment batch</p><div className="grid grid-cols-1 md:grid-cols-[1fr_170px] gap-2"><div className="max-h-32 overflow-y-auto space-y-1 border rounded p-2">{invoices.filter((i) => canRecordPaymentOn(i.status) && (i.openBalance || 0) > 0).map((inv) => <label key={inv.id} className="flex items-center justify-between gap-2 cursor-pointer"><span><input type="checkbox" className="mr-1.5" checked={selectedBatchInvoices.includes(inv.id)} onChange={(e) => setSelectedBatchInvoices((current) => e.target.checked ? [...current, inv.id] : current.filter((id) => id !== inv.id))} />{inv.invoiceNumber} · {formatMoney(inv.openBalance || 0, inv.currency)}</span><span className="text-gray-400">{inv.currency || "USD"}</span></label>) || <span className="text-gray-500">No cleared invoices available.</span>}</div><div className="space-y-2"><Input type="date" className="h-8 text-xs" value={batchDate} min={new Date().toISOString().slice(0, 10)} onChange={(e) => setBatchDate(e.target.value)} /><Textarea rows={2} className="text-xs resize-none" placeholder="Batch notes (optional)" value={batchNotes} onChange={(e) => setBatchNotes(e.target.value)} /><Button size="sm" className="w-full text-xs" disabled={batchLoading} onClick={createPaymentBatch}>Create draft</Button></div></div></div>
              <div><p className="font-medium mb-2">Existing batches</p><div className="max-h-52 overflow-y-auto space-y-2">{paymentBatches.length === 0 ? <p className="text-gray-500">No payment batches yet.</p> : paymentBatches.map((batch) => <div key={batch.paymentBatchId || batch.id} className="rounded border p-2.5 flex items-center justify-between gap-2"><div><p className="font-medium">{batch.batchNumber} · {formatMoney(batch.totalAmount, batch.currency)}</p><p className="text-gray-500 mt-0.5">{batch.status} · scheduled {batch.scheduledPaymentDate ? new Date(batch.scheduledPaymentDate).toLocaleDateString() : "—"} · {batch.items?.length || 0} invoices</p></div><div>{batch.status === "DRAFT" && <Button size="sm" variant="outline" className="h-7 text-xs" disabled={batchLoading} onClick={() => changeBatchStatus(batch, "approve")}>Approve</Button>}{batch.status === "APPROVED" && <Button size="sm" className="h-7 text-xs" disabled={batchLoading} onClick={() => changeBatchStatus(batch, "execute")}>Execute</Button>}</div></div>)}</div></div>
            </div>
          </DialogContent>
        </Dialog>

        {/* Submit Invoice Dialog (Vendor) */}
        <Dialog open={submitOpen} onOpenChange={setSubmitOpen}>
          <DialogContent className="sm:max-w-[620px] rounded max-h-[90vh] overflow-y-auto">
            <DialogHeader>
              <DialogTitle>Submit Invoice</DialogTitle>
              <DialogDescription>
                Submit an invoice against an approved purchase order.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-3 py-2">
              <div className="rounded border border-blue-200 bg-blue-50 p-3 space-y-2">
                <div className="flex items-start gap-2">
                  <FileSearch className="h-4 w-4 mt-0.5 text-blue-700" />
                  <div>
                    <p className="text-xs font-medium text-blue-900">Import the supplier invoice</p>
                    <p className="text-[10px] text-blue-700 mt-0.5">UBL or compatible XML is extracted into this draft. PDF and images are attached as source evidence for review.</p>
                  </div>
                </div>
                <Input
                  key={submitSourceFile?.name || "empty-source"}
                  type="file"
                  accept=".xml,.pdf,.png,.jpg,.jpeg"
                  className="h-8 bg-white text-xs file:text-xs"
                  disabled={eInvoiceLoading}
                  onChange={(event) => handleInvoiceSourceFile(event.target.files?.[0] || null)}
                />
                {eInvoiceLoading && <p className="text-[10px] text-blue-800 flex items-center gap-1"><Loader2 className="h-3 w-3 animate-spin" />Extracting invoice fields and lines…</p>}
                {submitSourceFile && !eInvoiceLoading && <p className="text-[10px] text-blue-800">Selected: {submitSourceFile.name} · original will be retained with the submitted invoice.</p>}
                {eInvoiceWarnings.length > 0 && (
                  <div className="rounded border border-amber-200 bg-amber-50 px-2 py-1.5 text-[10px] text-amber-900">
                    {eInvoiceWarnings.map((warning) => <p key={warning}>• {warning}</p>)}
                  </div>
                )}
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Purchase Order *</Label>
                <Select value={submitPoId} onValueChange={setSubmitPoId}>
                  <SelectTrigger className="h-8 text-xs">
                    <SelectValue placeholder="Select a PO..." />
                  </SelectTrigger>
                  <SelectContent>
                    {availablePOs.length === 0 ? (
                      <SelectItem value="none" disabled>No approved POs available</SelectItem>
                    ) : (
                      availablePOs.map((po) => (
                        <SelectItem key={po.id} value={po.id}>
                          {po.poNumber} — {formatMoney(po.totalAmount)}
                        </SelectItem>
                      ))
                    )}
                  </SelectContent>
                </Select>
              </div>
              <div className="grid grid-cols-[1fr_110px] gap-2">
                <div className="space-y-1.5">
                  <Label className="text-xs">Invoice Amount *</Label>
                  <Input
                    type="number"
                    min="0"
                    step="0.01"
                    value={submitAmount}
                    onChange={(e) => setSubmitAmount(e.target.value)}
                    placeholder="0.00"
                    className="h-8 text-xs"
                  />
                  {submitPoId && availablePOs.find((p) => p.id === submitPoId) && (
                    <p className="text-[10px] text-gray-500">
                      PO amount: {formatMoney(availablePOs.find((p) => p.id === submitPoId)?.totalAmount, submitCurrency)}
                    </p>
                  )}
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs">Currency</Label>
                  <Input className="h-8 text-xs uppercase" maxLength={8} value={submitCurrency} onChange={(e) => setSubmitCurrency(e.target.value.toUpperCase())} />
                </div>
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Vendor invoice #</Label>
                <Input
                  className="h-8 text-xs"
                  value={submitVendorInvoiceNumber}
                  onChange={(e) => setSubmitVendorInvoiceNumber(e.target.value)}
                  placeholder="Optional supplier reference"
                />
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Due date</Label>
                <Input
                  type="date"
                  className="h-8 text-xs"
                  value={submitDueDate}
                  onChange={(e) => setSubmitDueDate(e.target.value)}
                />
              </div>
              <div className="space-y-2 rounded border border-gray-200 p-2.5">
                <div className="flex items-center justify-between"><div><Label className="text-xs">Invoice lines</Label><p className="text-[10px] text-gray-500 mt-0.5">Optional now; lines enable receipt-level matching later.</p></div><Button type="button" variant="outline" size="sm" className="h-7 text-xs" onClick={() => setSubmitLines((lines) => [...lines, { itemCode: "", description: "", quantity: "1", unitPrice: "", taxAmount: "0" }])}>Add line</Button></div>
                {submitLines.map((line, index) => (
                  <div key={index} className="grid grid-cols-[1.2fr_.65fr_.8fr_.65fr_auto] gap-1.5 items-end">
                    <div><Label className="text-[10px]">Item code</Label><Input className="h-7 text-xs" value={line.itemCode} onChange={(e) => setSubmitLines((lines) => lines.map((entry, i) => i === index ? { ...entry, itemCode: e.target.value } : entry))} /></div>
                    <div><Label className="text-[10px]">Qty</Label><Input type="number" min="0.0001" className="h-7 text-xs" value={line.quantity} onChange={(e) => setSubmitLines((lines) => lines.map((entry, i) => i === index ? { ...entry, quantity: e.target.value } : entry))} /></div>
                    <div><Label className="text-[10px]">Unit price</Label><Input type="number" min="0" step="0.01" className="h-7 text-xs" value={line.unitPrice} onChange={(e) => setSubmitLines((lines) => lines.map((entry, i) => i === index ? { ...entry, unitPrice: e.target.value } : entry))} /></div>
                    <div><Label className="text-[10px]">Tax</Label><Input type="number" min="0" step="0.01" className="h-7 text-xs" value={line.taxAmount} onChange={(e) => setSubmitLines((lines) => lines.map((entry, i) => i === index ? { ...entry, taxAmount: e.target.value } : entry))} /></div>
                    <Button type="button" variant="ghost" size="sm" className="h-7 px-2 text-red-600" onClick={() => setSubmitLines((lines) => lines.filter((_, i) => i !== index))}>×</Button>
                  </div>
                ))}
                {submitLines.length > 0 && <p className="text-[10px] text-gray-500 text-right">Lines + tax: {formatMoney(submitLines.reduce((sum, line) => sum + Number(line.quantity || 0) * Number(line.unitPrice || 0) + Number(line.taxAmount || 0), 0))}</p>}
              </div>
            </div>
            <DialogFooter>
              <Button variant="outline" size="sm" onClick={() => setSubmitOpen(false)}>Cancel</Button>
              <Button size="sm" disabled={submitLoading || !submitPoId || !submitAmount} onClick={handleSubmitInvoice}>
                {submitLoading && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
                Submit Invoice
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        {/* 3-Way Match Validation Dialog (Officer) */}
        <Dialog open={matchOpen} onOpenChange={(o) => { setMatchOpen(o); if (!o) setMatchResult(null); }}>
          <DialogContent className="sm:max-w-[480px] rounded">
            <DialogHeader>
              <DialogTitle>3-Way Match Validation</DialogTitle>
              <DialogDescription>
                Validate invoice {matchInvoice?.invoiceNumber} against PO {matchInvoice?.poNumber} and delivery receipt.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-3 py-2">
              <div className="rounded-md bg-gray-50 p-3 text-xs space-y-1">
                <p><span className="text-gray-500">Invoice:</span> <span className="font-medium">{matchInvoice?.invoiceNumber}</span></p>
                <p><span className="text-gray-500">Invoice Amount:</span> <span className="font-medium">{formatMoney(matchInvoice?.invoiceAmount)}</span></p>
                <p><span className="text-gray-500">PO Reference:</span> <span className="font-medium">{matchInvoice?.poNumber}</span></p>
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs">Delivery Receipt *</Label>
                {poDeliveries.length > 0 ? (
                  <Select value={matchDeliveryId} onValueChange={handleMatchDeliverySelect}>
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Select a delivery receipt..." />
                    </SelectTrigger>
                    <SelectContent>
                      {poDeliveries.map((d: any) => {
                        const id = String(d.deliveryId || d.id);
                        const qty = d.quantityDelivered ?? d.quantity ?? "?";
                        const status = d.deliveryStatus || d.status || "";
                        const date = d.actualDate || d.deliveryDate;
                        const dateLabel = date ? new Date(date).toLocaleDateString() : "";
                        return (
                          <SelectItem key={id} value={id}>
                            {formatDelRef(id)} — {qty} units{dateLabel ? ` · ${dateLabel}` : ""}{status ? ` (${status})` : ""}
                          </SelectItem>
                        );
                      })}
                    </SelectContent>
                  </Select>
                ) : (
                  <p className="text-[10px] text-amber-700 bg-amber-50 border border-amber-100 rounded px-3 py-2">
                    No delivery receipts found for {matchInvoice?.poNumber}. Record a delivery for this PO first.
                  </p>
                )}
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label className="text-xs">PO Amount ($) *</Label>
                  <Input
                    type="number"
                    value={matchPoAmount}
                    onChange={(e) => setMatchPoAmount(e.target.value)}
                    placeholder="0.00"
                    className="h-8 text-xs"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label className="text-xs">PO Quantity *</Label>
                  <Input
                    type="number"
                    value={matchPoQuantity}
                    onChange={(e) => setMatchPoQuantity(e.target.value)}
                    placeholder="0"
                    className="h-8 text-xs"
                  />
                </div>
              </div>

              {/* Match result */}
              {matchResult && (
                <div className={`rounded-md p-3 text-xs flex items-start gap-2 ${
                  matchResult.status === "MATCHED"
                    ? "bg-emerald-50 text-emerald-700"
                    : "bg-red-50 text-red-700"
                }`}>
                  {matchResult.status === "MATCHED"
                    ? <CheckCircle className="h-4 w-4 shrink-0 mt-0.5" />
                    : <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" />}
                  <div>
                    <p className="font-medium">{matchResult.status === "MATCHED" ? "Match Successful" : "Mismatch Detected"}</p>
                    {matchResult.mismatchReason && <p className="mt-0.5">{matchResult.mismatchReason}</p>}
                  </div>
                </div>
              )}
            </div>
            <DialogFooter>
              <Button variant="outline" size="sm" onClick={() => { setMatchOpen(false); setMatchResult(null); }}>
                {matchResult ? "Close" : "Cancel"}
              </Button>
              {!matchResult && (
                <Button
                  size="sm"
                  disabled={matchLoading || !matchDeliveryId || !matchPoAmount || !matchPoQuantity}
                  onClick={handleThreeWayMatch}
                >
                  {matchLoading && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
                  <Scale className="mr-1.5 h-3.5 w-3.5" />
                  Run Validation
                </Button>
              )}
            </DialogFooter>
          </DialogContent>
        </Dialog>

        {/* Resolve Dispute Dialog */}
        <Dialog open={resolveOpen} onOpenChange={(o) => { setResolveOpen(o); if (!o) { setResolveResolution(""); setResolveDisputeId(null); } }}>
          <DialogContent className="sm:max-w-[440px] rounded">
            <DialogHeader>
              <DialogTitle>Resolve Invoice Dispute</DialogTitle>
              <DialogDescription>
                Provide a resolution for the dispute on {resolveInvoice?.invoiceNumber}.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-3 py-2">
              {resolveDisputeId === null && (
                <div className="flex items-center gap-2 text-xs text-gray-500">
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                  Looking up dispute record…
                </div>
              )}
              {resolveDisputeId === null ? null : resolveDisputeDesc ? (
                <div className="rounded-md bg-amber-50 border border-amber-200 px-3 py-2 text-xs text-amber-800">
                  <p className="font-medium mb-0.5">Dispute reason:</p>
                  <p>{resolveDisputeDesc}</p>
                </div>
              ) : null}
              {resolveDisputeId !== null && (
                <>
                  {resolveEvidenceDocs.length > 0 && (
                    <div className="rounded border px-2 py-1.5 space-y-1">
                      <p className="text-[11px] font-medium text-gray-700">Linked dispute evidence</p>
                      {resolveEvidenceDocs.map((doc: any) => (
                        <div key={doc.documentId} className="flex items-center justify-between gap-2 text-[11px]">
                          <span className="truncate">{doc.filename}</span>
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            className="h-6 px-1.5"
                            onClick={() => downloadInvoiceDocument(doc)}
                          >
                            <Download className="h-3 w-3" />
                          </Button>
                        </div>
                      ))}
                    </div>
                  )}
                  <div className="space-y-1.5">
                    <Label className="text-xs">Outcome *</Label>
                    <Select value={resolveOutcome} onValueChange={(v) => setResolveOutcome(v as "APPROVE_INVOICE" | "REJECT_INVOICE" | "REQUEST_CORRECTION")}>
                      <SelectTrigger className="h-8 text-xs">
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="APPROVE_INVOICE">Approve invoice for payment</SelectItem>
                        <SelectItem value="REJECT_INVOICE">Reject invoice</SelectItem>
                        <SelectItem value="REQUEST_CORRECTION">Request supplier correction</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>
                  {(resolveOutcome === "REJECT_INVOICE" || resolveOutcome === "REQUEST_CORRECTION") && resolveEvidenceDocs.length === 0 && (
                    <p className="text-[11px] text-amber-800 bg-amber-50 border border-amber-200 rounded px-2 py-1.5">
                      Upload dispute evidence on the invoice before resolving with this outcome.
                    </p>
                  )}
                  <Label className="text-xs">Resolution notes *</Label>
                  <Textarea
                    value={resolveResolution}
                    onChange={(e) => setResolveResolution(e.target.value)}
                    placeholder="Describe how the dispute was resolved..."
                    rows={4}
                    className="text-xs resize-none"
                  />
                </>
              )}
            </div>
            <DialogFooter>
              <Button variant="outline" size="sm" onClick={() => setResolveOpen(false)}>Cancel</Button>
              <Button
                size="sm"
                disabled={resolveLoading || !resolveResolution.trim() || !resolveDisputeId}
                onClick={handleResolveDispute}
              >
                {resolveLoading && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
                <ShieldCheck className="mr-1.5 h-3.5 w-3.5" />
                Mark Resolved
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        {/* Dispute Dialog */}
        <Dialog open={disputeOpen} onOpenChange={setDisputeOpen}>
          <DialogContent className="sm:max-w-[420px] rounded">
            <DialogHeader>
              <DialogTitle>Raise Invoice Dispute</DialogTitle>
              <DialogDescription>
                Flag invoice {disputeInvoice?.invoiceNumber} for dispute resolution.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-2 py-2">
              <Label className="text-xs">Reason for Dispute *</Label>
              <Textarea
                value={disputeReason}
                onChange={(e) => setDisputeReason(e.target.value)}
                placeholder="Describe the discrepancy or issue..."
                rows={4}
                className="text-xs resize-none"
              />
              <div className="space-y-1.5">
                <Label className="text-xs">Evidence file (optional)</Label>
                <Input type="file" accept=".pdf,.xml,.png,.jpg,.jpeg" className="h-8 text-xs file:text-xs" onChange={(e) => setDisputeEvidenceFile(e.target.files?.[0] || null)} />
              </div>
            </div>
            <DialogFooter>
              <Button variant="outline" size="sm" onClick={() => setDisputeOpen(false)}>Cancel</Button>
              <Button
                size="sm"
                variant="destructive"
                disabled={disputeLoading || !disputeReason.trim()}
                onClick={handleDispute}
              >
                {disputeLoading && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
                Raise Dispute
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </DashboardLayout>
    </RequireAccess>
  );
}
