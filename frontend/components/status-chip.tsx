"use client";

import { statusChipClass, statusLabel } from "@/lib/status-styles";
import { cn } from "@/lib/utils";

/** Consistent status chip used across Buy pipeline pages. */
export function StatusChip({
  status,
  className,
  label,
}: {
  status: string | null | undefined;
  className?: string;
  /** Override display text */
  label?: string;
}) {
  return (
    <span className={cn(statusChipClass(status), className)}>
      {label ?? statusLabel(status)}
    </span>
  );
}
