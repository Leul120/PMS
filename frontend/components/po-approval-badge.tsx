"use client";

import { cn } from "@/lib/utils";

export function PoApprovalBadge({
  status,
  requiredApproverRole,
  autoApproved,
  currentLevel,
  maxLevel,
  approvalMode,
  className,
}: {
  amount?: number;
  status?: string;
  requiredApproverRole?: string | null;
  autoApproved?: boolean;
  currentLevel?: number | null;
  maxLevel?: number | null;
  approvalMode?: string | null;
  className?: string;
}) {
  const s = status?.toLowerCase() || "";
  const isPending = s.includes("pending") || s === "draft";
  if (!isPending) return null;

  const sequential =
    approvalMode === "SEQUENTIAL" && maxLevel != null && maxLevel > 1;
  const levelHint = sequential
    ? ` · L${currentLevel || 1}/${maxLevel}`
    : "";

  const hint = autoApproved || !requiredApproverRole
    ? "Auto-approved"
    : `Requires ${requiredApproverRole} approval${levelHint}`;

  const cls = autoApproved
    ? "bg-gray-50 text-gray-600 border-gray-200"
    : "bg-amber-50 text-amber-800 border-amber-200";

  return (
    <span
      className={cn(
        "inline-flex mt-0.5 max-w-[220px] px-1.5 py-0.5 rounded border text-[9px] font-medium leading-tight",
        cls,
        className,
      )}
      title={hint}
    >
      {hint}
    </span>
  );
}
