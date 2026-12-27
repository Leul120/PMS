"use client";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter,
  DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import { formatMoney } from "@/lib/format";
import { Gavel, Loader2 } from "lucide-react";

export function SubmitBidDialog({
  open,
  onOpenChange,
  rfq,
  isAuction,
  isRevising,
  bidAmount,
  setBidAmount,
  bidDeliveryDays,
  setBidDeliveryDays,
  bidProposal,
  setBidProposal,
  loading,
  onSubmit,
  deadlineLabel,
  deadlineUrgent,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  rfq: {
    id: string;
    title?: string;
    category?: string;
    maxBudget?: number;
    deadline?: string;
  } | null;
  isAuction: boolean;
  isRevising: boolean;
  bidAmount: string;
  setBidAmount: (v: string) => void;
  bidDeliveryDays: string;
  setBidDeliveryDays: (v: string) => void;
  bidProposal: string;
  setBidProposal: (v: string) => void;
  loading: boolean;
  onSubmit: () => void;
  deadlineLabel: string;
  deadlineUrgent: boolean;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-[500px] rounded">
        <DialogHeader>
          <DialogTitle className="text-sm flex items-center gap-2">
            <Gavel className="h-4 w-4 text-primary" />
            {isRevising ? "Revise Your Bid" : "Submit Your Bid"}
          </DialogTitle>
          <DialogDescription className="text-xs">
            {rfq?.title} &mdash; Budget:{" "}
            {rfq?.maxBudget ? formatMoney(rfq.maxBudget) : "Not specified"}
            {isAuction ? " · Reverse auction — new amount must be lower" : ""}
          </DialogDescription>
        </DialogHeader>
        {rfq && (
          <div className="space-y-3 py-2">
            <div className="rounded border border-gray-100 bg-gray-50 p-3 grid grid-cols-3 gap-3 text-xs">
              <div>
                <p className="text-gray-400 mb-0.5">Category</p>
                <p className="font-medium text-gray-700">{rfq.category || "—"}</p>
              </div>
              <div>
                <p className="text-gray-400 mb-0.5">Budget</p>
                <p className="font-medium text-gray-700">
                  {rfq.maxBudget ? formatMoney(rfq.maxBudget) : "—"}
                </p>
              </div>
              <div>
                <p className="text-gray-400 mb-0.5">Deadline</p>
                <p className={`font-medium ${deadlineUrgent ? "text-red-600" : "text-gray-700"}`}>
                  {deadlineLabel || "—"}
                </p>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Bid Amount *</Label>
                <Input
                  type="number"
                  min="0"
                  step="0.01"
                  value={bidAmount}
                  onChange={(e) => setBidAmount(e.target.value)}
                  placeholder="0.00"
                  className="h-8 text-xs rounded"
                />
                {rfq.maxBudget && bidAmount && parseFloat(bidAmount) > rfq.maxBudget && (
                  <p className="text-[10px] text-amber-600">
                    Exceeds budget of {formatMoney(rfq.maxBudget)}
                  </p>
                )}
              </div>
              <div className="space-y-1.5">
                <Label className="text-xs font-medium">Delivery Days</Label>
                <Input
                  type="number"
                  min="1"
                  value={bidDeliveryDays}
                  onChange={(e) => setBidDeliveryDays(e.target.value)}
                  placeholder="e.g. 14"
                  className="h-8 text-xs rounded"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs font-medium">Technical Proposal</Label>
              <textarea
                value={bidProposal}
                onChange={(e) => setBidProposal(e.target.value)}
                placeholder="Describe your approach, qualifications, and why you're the best choice..."
                rows={5}
                className="w-full rounded border border-gray-200 px-3 py-2 text-xs resize-none focus:outline-none focus:ring-2 focus:ring-primary/50"
              />
            </div>
          </div>
        )}
        <DialogFooter>
          <Button variant="outline" size="sm" className="rounded" onClick={() => onOpenChange(false)}>
            Cancel
          </Button>
          <Button size="sm" className="rounded" disabled={loading || !bidAmount} onClick={onSubmit}>
            {loading && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
            {isRevising ? "Revise Bid" : "Submit Bid"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
