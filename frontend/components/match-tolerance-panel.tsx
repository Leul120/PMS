"use client";

import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { matchToleranceApi } from "@/lib/api";
import { useToast } from "@/hooks/use-toast";
import { useAuthStore } from "@/lib/auth-store";
import { Loader2 } from "lucide-react";

export function MatchTolerancePanel() {
  const { toast } = useToast();
  const canEdit = useAuthStore((s) => s.hasPermission("settings:update"));
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [qty, setQty] = useState("0");
  const [price, setPrice] = useState("0");
  const [amount, setAmount] = useState("0");

  useEffect(() => {
    matchToleranceApi
      .get()
      .then((data) => {
        setQty(String(data.quantityTolerancePercent ?? 0));
        setPrice(String(data.priceTolerancePercent ?? 0));
        setAmount(String(data.amountTolerancePercent ?? data.priceTolerancePercent ?? 0));
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  async function save() {
    setSaving(true);
    try {
      await matchToleranceApi.upsert({
        quantityTolerancePercent: Number(qty) || 0,
        priceTolerancePercent: Number(price) || 0,
        amountTolerancePercent: Number(amount) || 0,
      });
      toast({ title: "Saved", description: "Match tolerances updated." });
    } catch (err) {
      toast({
        title: "Save failed",
        description: err instanceof Error ? err.message : "Could not save tolerances",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  }

  if (loading) {
    return (
      <div className="flex items-center gap-2 text-xs text-gray-500 p-4">
        <Loader2 className="h-3.5 w-3.5 animate-spin" /> Loading…
      </div>
    );
  }

  return (
    <div className="border border-gray-200 rounded overflow-hidden">
      <div className="px-4 py-3 border-b border-gray-100">
        <p className="text-xs font-medium text-gray-700">3-Way Match Tolerances</p>
        <p className="text-[11px] text-gray-500 mt-0.5">
          Allow percentage variance between PO, delivery, and invoice before flagging a mismatch. 0% = exact match.
        </p>
      </div>
      <div className="p-4 grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div className="space-y-1">
          <Label className="text-xs text-gray-500">Quantity %</Label>
          <Input type="number" min={0} step="0.1" value={qty} disabled={!canEdit}
            onChange={(e) => setQty(e.target.value)} className="h-8 text-xs" />
        </div>
        <div className="space-y-1">
          <Label className="text-xs text-gray-500">Price %</Label>
          <Input type="number" min={0} step="0.1" value={price} disabled={!canEdit}
            onChange={(e) => setPrice(e.target.value)} className="h-8 text-xs" />
        </div>
        <div className="space-y-1">
          <Label className="text-xs text-gray-500">Amount %</Label>
          <Input type="number" min={0} step="0.1" value={amount} disabled={!canEdit}
            onChange={(e) => setAmount(e.target.value)} className="h-8 text-xs" />
        </div>
      </div>
      {canEdit && (
        <div className="px-4 pb-4">
          <Button size="sm" className="text-xs" disabled={saving} onClick={save}>
            {saving && <Loader2 className="h-3 w-3 mr-1 animate-spin" />}
            Save tolerances
          </Button>
        </div>
      )}
    </div>
  );
}
