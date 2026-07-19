"use client";

import { useEffect, useState } from "react";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { requisitionApi } from "@/lib/api";
import { useToast } from "@/hooks/use-toast";
import { Loader2 } from "lucide-react";

type LineState = {
  itemId: number;
  itemName: string;
  remaining: number;
  selected: boolean;
  quantity: number;
  category?: string;
  estimatedUnitPrice?: number;
};

interface RequisitionSplitDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  requisition: any | null;
  onSplitSuccess: (split: any, requisition: any) => void;
}

export function RequisitionSplitDialog({
  open,
  onOpenChange,
  requisition,
  onSplitSuccess,
}: RequisitionSplitDialogProps) {
  const { toast } = useToast();
  const [lines, setLines] = useState<LineState[]>([]);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open || !requisition) return;
    const items = (requisition.items ?? []).map((item: any) => {
      const qty = Number(item.quantity) || 0;
      const alloc = Number(item.allocatedQuantity) || 0;
      const remaining =
        item.remainingQuantity != null ? Number(item.remainingQuantity) : Math.max(0, qty - alloc);
      return {
        itemId: Number(item.itemId),
        itemName: item.itemName || item.itemCode || `Item ${item.itemId}`,
        remaining,
        selected: remaining > 0,
        quantity: remaining,
        category: item.category,
        estimatedUnitPrice: item.estimatedUnitPrice,
      } as LineState;
    }).filter((l: LineState) => l.remaining > 0);
    setLines(items);
  }, [open, requisition]);

  async function handleSubmit() {
    if (!requisition) return;
    const selected = lines.filter((l) => l.selected && l.quantity > 0);
    if (selected.length === 0) {
      toast({ title: "Select lines", description: "Choose at least one line with quantity.", variant: "destructive" });
      return;
    }
    for (const line of selected) {
      if (line.quantity > line.remaining) {
        toast({
          title: "Invalid quantity",
          description: `${line.itemName}: max remaining is ${line.remaining}`,
          variant: "destructive",
        });
        return;
      }
    }
    setSaving(true);
    try {
      const split = await requisitionApi.split(requisition.requisitionId, {
        items: selected.map((l) => ({ itemId: l.itemId, quantity: l.quantity })),
      });
      toast({ title: "Lines allocated", description: "Continue to create RFQ/RFI for this split." });
      onSplitSuccess(split, requisition);
      onOpenChange(false);
    } catch (err) {
      toast({
        title: "Split failed",
        description: err instanceof Error ? err.message : "Could not split requisition",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-[520px] rounded">
        <DialogHeader>
          <DialogTitle className="text-sm">Split & Source</DialogTitle>
          <DialogDescription className="text-xs">
            Allocate selected lines from {requisition?.requisitionNumber || "this requisition"} for a new RFQ/RFI.
            Remaining quantity stays open for later splits.
          </DialogDescription>
        </DialogHeader>
        <div className="space-y-2 max-h-[360px] overflow-y-auto">
          {lines.length === 0 ? (
            <p className="text-xs text-gray-500">No open quantity left to source.</p>
          ) : (
            lines.map((line) => (
              <div key={line.itemId} className="border rounded px-2 py-2 flex items-center gap-2 text-xs">
                <input
                  type="checkbox"
                  checked={line.selected}
                  onChange={(e) =>
                    setLines((prev) =>
                      prev.map((l) =>
                        l.itemId === line.itemId ? { ...l, selected: e.target.checked } : l
                      )
                    )
                  }
                />
                <div className="flex-1 min-w-0">
                  <p className="font-medium truncate">{line.itemName}</p>
                  <p className="text-[10px] text-gray-500">Remaining {line.remaining}</p>
                </div>
                <div className="w-20">
                  <Label className="text-[10px] text-gray-500">Qty</Label>
                  <Input
                    type="number"
                    min={1}
                    max={line.remaining}
                    disabled={!line.selected}
                    value={line.quantity}
                    onChange={(e) =>
                      setLines((prev) =>
                        prev.map((l) =>
                          l.itemId === line.itemId
                            ? { ...l, quantity: Number(e.target.value) || 0 }
                            : l
                        )
                      )
                    }
                    className="h-7 text-xs"
                  />
                </div>
              </div>
            ))
          )}
        </div>
        <DialogFooter>
          <Button variant="outline" size="sm" onClick={() => onOpenChange(false)}>Cancel</Button>
          <Button size="sm" disabled={saving || lines.length === 0} onClick={handleSubmit}>
            {saving && <Loader2 className="h-3 w-3 mr-1 animate-spin" />}
            Allocate & Continue
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
