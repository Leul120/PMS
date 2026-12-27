"use client";

import { useEffect, useState } from "react";
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import {
  Select, SelectContent, SelectItem, SelectTrigger, SelectValue,
} from "@/components/ui/select";
import { invoiceApi } from "@/lib/api";
import { formatMoney } from "@/lib/format";
import { useToast } from "@/hooks/use-toast";
import { Loader2 } from "lucide-react";

type Props = {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  invoice: {
    id: string;
    invoiceNumber?: string;
    invoiceAmount: number;
    amountPaid?: number;
    openBalance?: number;
    status?: string;
  } | null;
  hasPendingAdjustments?: boolean;
  onSuccess: () => void;
};

export function RecordPaymentDialog({ open, onOpenChange, invoice, hasPendingAdjustments, onSuccess }: Props) {
  const { toast } = useToast();
  const openBalance = Math.max(
    0,
    invoice?.openBalance != null
      ? Number(invoice.openBalance)
      : Number(invoice?.invoiceAmount || 0) - Number(invoice?.amountPaid || 0)
  );
  const [amount, setAmount] = useState("");
  const [method, setMethod] = useState("WIRE");
  const [reference, setReference] = useState("");
  const [notes, setNotes] = useState("");
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (open && invoice) {
      setAmount(String(openBalance > 0 ? openBalance : Number(invoice.invoiceAmount || 0)));
      setMethod("WIRE");
      setReference("");
      setNotes("");
    }
  }, [open, invoice, openBalance]);

  async function submit(payInFull = false) {
    if (!invoice) return;
    const payAmount = payInFull ? openBalance : parseFloat(amount);
    if (!Number.isFinite(payAmount) || payAmount <= 0) {
      toast({ title: "Invalid amount", description: "Enter a positive payment amount.", variant: "destructive" });
      return;
    }
    try {
      setLoading(true);
      await invoiceApi.recordPayment(invoice.id, {
        amount: payAmount,
        method,
        reference: reference.trim() || undefined,
        notes: notes.trim() || undefined,
      });
      toast({
        title: payAmount >= openBalance - 0.001 ? "Invoice paid" : "Payment recorded",
        description: `${formatMoney(payAmount)} applied to ${invoice.invoiceNumber || "invoice"}.`,
      });
      onOpenChange(false);
      onSuccess();
    } catch (err) {
      toast({
        title: "Payment failed",
        description: err instanceof Error ? err.message : "Could not record payment",
        variant: "destructive",
      });
    } finally {
      setLoading(false);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-[440px] rounded">
        <DialogHeader>
          <DialogTitle>Record payment</DialogTitle>
          <DialogDescription className="text-xs">
            {invoice?.invoiceNumber || "Invoice"} — open balance{" "}
            <span className="font-medium text-gray-800">{formatMoney(openBalance)}</span>
          </DialogDescription>
        </DialogHeader>
        {hasPendingAdjustments ? (
          <p className="text-xs text-amber-800 bg-amber-50 border border-amber-200 rounded px-3 py-2">
            Resolve pending credit/debit notes before recording payment.
          </p>
        ) : (
        <div className="space-y-3 py-1">
          <div className="space-y-1.5">
            <Label className="text-xs">Amount *</Label>
            <Input
              type="number"
              min={0.01}
              step="0.01"
              className="h-8 text-xs"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
            />
          </div>
          <div className="space-y-1.5">
            <Label className="text-xs">Method *</Label>
            <Select value={method} onValueChange={setMethod}>
              <SelectTrigger className="h-8 text-xs">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="WIRE">Wire</SelectItem>
                <SelectItem value="CHEQUE">Cheque</SelectItem>
                <SelectItem value="CARD">Card</SelectItem>
                <SelectItem value="OTHER">Other</SelectItem>
              </SelectContent>
            </Select>
          </div>
          <div className="space-y-1.5">
            <Label className="text-xs">Reference</Label>
            <Input
              className="h-8 text-xs"
              placeholder="Wire ref / cheque #"
              value={reference}
              onChange={(e) => setReference(e.target.value)}
            />
          </div>
          <div className="space-y-1.5">
            <Label className="text-xs">Notes</Label>
            <Textarea
              className="text-xs resize-none"
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
            />
          </div>
        </div>
        )}
        <DialogFooter className="gap-2 sm:gap-0">
          <Button variant="outline" size="sm" onClick={() => onOpenChange(false)}>Cancel</Button>
          {!hasPendingAdjustments && openBalance > 0 && (
            <Button
              variant="outline"
              size="sm"
              className="text-xs"
              disabled={loading}
              onClick={() => submit(true)}
            >
              Pay in full
            </Button>
          )}
          <Button size="sm" className="text-xs" disabled={loading || hasPendingAdjustments} onClick={() => submit(false)}>
            {loading && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
            Record payment
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
