"use client";

import Link from "next/link";
import { cn } from "@/lib/utils";
import { ChevronRight } from "lucide-react";

export type PipelineStep =
  | "requisition"
  | "rfq"
  | "orders"
  | "delivery"
  | "invoice"
  | "inventory";

const STEPS: { id: PipelineStep; label: string; href: string }[] = [
  { id: "requisition", label: "Request", href: "/requisitions" },
  { id: "rfq", label: "Source", href: "/rfq" },
  { id: "orders", label: "Orders", href: "/orders" },
  { id: "delivery", label: "Receive", href: "/deliveries" },
  { id: "invoice", label: "Pay", href: "/invoices" },
  { id: "inventory", label: "Stock", href: "/inventory" },
];

/** @deprecated Use PipelineStep "orders" — kept for call sites during migration. */
export type LegacyPipelineStep = "award" | "po" | "fulfillment";

function resolveActive(activeStep: PipelineStep | LegacyPipelineStep): PipelineStep {
  if (activeStep === "award" || activeStep === "po" || activeStep === "fulfillment") {
    return "orders";
  }
  return activeStep;
}

export function ProcurementPipelineBanner({
  activeStep,
}: {
  activeStep: PipelineStep | LegacyPipelineStep;
}) {
  const resolved = resolveActive(activeStep);
  const activeIdx = STEPS.findIndex((s) => s.id === resolved);

  return (
    <nav
      aria-label="Procurement workflow"
      className="flex flex-wrap items-center gap-1 px-3 py-2 bg-gray-50 border border-gray-200 rounded text-[10px] text-gray-500"
    >
      <span className="font-medium text-gray-600 mr-1">Pipeline:</span>
      {STEPS.map((step, idx) => (
        <span key={step.id} className="flex items-center gap-1">
          {idx > 0 && <ChevronRight className="h-3 w-3 text-gray-300" aria-hidden />}
          <Link
            href={step.href}
            aria-current={idx === activeIdx ? "step" : undefined}
            className={cn(
              "px-1.5 py-0.5 rounded transition-colors",
              idx === activeIdx
                ? "bg-emerald-100 text-emerald-800 font-semibold"
                : idx < activeIdx
                ? "text-gray-600 hover:text-emerald-700"
                : "text-gray-400 hover:text-gray-600",
            )}
          >
            {step.label}
          </Link>
        </span>
      ))}
    </nav>
  );
}
