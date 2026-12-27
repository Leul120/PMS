/** Shared status chip styles — normalize any backend casing to one look. */

export type StatusTone = "success" | "warning" | "danger" | "info" | "neutral" | "muted";

const TONE_CLASS: Record<StatusTone, string> = {
  success: "bg-emerald-100 text-emerald-700",
  warning: "bg-amber-100 text-amber-700",
  danger: "bg-red-100 text-red-700",
  info: "bg-blue-100 text-blue-700",
  neutral: "bg-gray-100 text-gray-600",
  muted: "bg-gray-100 text-gray-500",
};

/** Map normalized UPPER keys → tone. Covers PO Title Case via normalizeStatusKey. */
const STATUS_TONE: Record<string, StatusTone> = {
  // Generic / shared
  ACTIVE: "success",
  INACTIVE: "muted",
  DRAFT: "neutral",
  OPEN: "success",
  CLOSED: "muted",
  CANCELLED: "danger",
  CANCELED: "danger",
  REJECTED: "danger",
  PENDING: "warning",
  APPROVED: "success",
  COMPLETED: "success",

  // Requisition
  PENDING_APPROVAL: "warning",
  SUBMITTED: "info",
  SOURCED: "info",
  CONVERTED: "success",

  // PO (normalized from "Pending Approval", "In Transit", etc.)
  PENDINGAPPROVAL: "warning",
  ACKNOWLEDGED: "info",
  ISSUED: "info",
  PARTIALLYRECEIVED: "info",
  PARTIALLY_RECEIVED: "info",
  DELIVERED: "success",
  INTRANSIT: "info",
  IN_TRANSIT: "info",
  SHIPPED: "info",
  DELAYED: "danger",

  // Invoice
  VALIDATED: "success",
  PAID: "success",
  PARTIALLY_PAID: "info",
  PARTIALLYPAID: "info",
  DISPUTED: "danger",
  AWAITING_CORRECTION: "warning",
  DISCREPANCY: "danger",

  // RFQ / auction
  AWARDED: "success",
  EVALUATING: "info",
  SEALED: "info",

  // Contract
  EXPIRED: "muted",
  TERMINATED: "danger",

  // Vendor
  VERIFIED: "success",
  SUSPENDED: "danger",
  LOCKED: "danger",
};

/** Strip spaces/underscores/case → lookup key. "Pending Approval" → PENDINGAPPROVAL */
export function normalizeStatusKey(status: string | null | undefined): string {
  if (!status) return "";
  return String(status)
    .trim()
    .toUpperCase()
    .replace(/[\s-]+/g, "_")
    .replace(/_+/g, "_");
}

function toneFor(status: string | null | undefined): StatusTone {
  const key = normalizeStatusKey(status);
  if (!key) return "neutral";
  if (STATUS_TONE[key]) return STATUS_TONE[key];
  // Also try without underscores (PO Title Case path)
  const compact = key.replace(/_/g, "");
  if (STATUS_TONE[compact]) return STATUS_TONE[compact];
  if (key.includes("APPROV") && !key.includes("PENDING")) return "success";
  if (key.includes("PENDING") || key.includes("DRAFT")) return "warning";
  if (key.includes("REJECT") || key.includes("CANCEL") || key.includes("DISPUTE")) return "danger";
  if (key.includes("TRANSIT") || key.includes("SHIP")) return "info";
  return "neutral";
}

export function statusToneClass(status: string | null | undefined): string {
  return TONE_CLASS[toneFor(status)];
}

/** Human label: keep original if Title Case-ish, else prettify UPPER_SNAKE. */
export function statusLabel(status: string | null | undefined): string {
  if (!status?.trim()) return "—";
  const s = status.trim();
  if (s.includes(" ") || /[a-z]/.test(s)) return s;
  return s
    .split(/_+/)
    .map((w) => w.charAt(0) + w.slice(1).toLowerCase())
    .join(" ");
}

/** Tailwind classes for an inline status chip. */
export function statusChipClass(status: string | null | undefined): string {
  return `inline-flex px-1.5 py-0.5 rounded text-[10px] font-medium ${statusToneClass(status)}`;
}
