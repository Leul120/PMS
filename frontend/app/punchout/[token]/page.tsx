"use client";

import { useEffect, useMemo, useState } from "react";
import { useParams, useRouter } from "next/navigation";
import { punchoutApi } from "@/lib/api";
import { formatMoney } from "@/lib/format";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useToast } from "@/hooks/use-toast";
import { Loader2, ShoppingCart, CheckCircle2 } from "lucide-react";

interface CatalogItem {
  supplierPartId: string;
  name: string;
  description?: string;
  unit?: string;
  unitPrice: number;
  currency?: string;
  category?: string;
  inventoryItemId?: number;
}

interface CartLine extends CatalogItem {
  quantity: number;
}

export default function PunchoutShopPage() {
  const params = useParams();
  const router = useRouter();
  const { toast } = useToast();
  const sessionToken = String(params.token || "");

  const [loading, setLoading] = useState(true);
  const [catalog, setCatalog] = useState<CatalogItem[]>([]);
  const [cart, setCart] = useState<Record<string, CartLine>>({});
  const [checkingOut, setCheckingOut] = useState(false);
  const [done, setDone] = useState<{ requisitionNumber: string; redirectUrl: string } | null>(null);

  useEffect(() => {
    if (!sessionToken) return;
    punchoutApi.getCatalog(sessionToken)
      .then((res) => setCatalog(res.catalog || []))
      .catch((err) => {
        toast({
          title: "Catalog unavailable",
          description: err instanceof Error ? err.message : "Invalid or expired session",
          variant: "destructive",
        });
      })
      .finally(() => setLoading(false));
  }, [sessionToken]);

  const lines = useMemo(() => Object.values(cart).filter((l) => l.quantity > 0), [cart]);
  const total = lines.reduce((s, l) => s + l.quantity * Number(l.unitPrice || 0), 0);

  function setQty(item: CatalogItem, qty: number) {
    setCart((prev) => {
      const next = { ...prev };
      if (qty <= 0) {
        delete next[item.supplierPartId];
      } else {
        next[item.supplierPartId] = { ...item, quantity: qty };
      }
      return next;
    });
  }

  async function checkout() {
    if (lines.length === 0) {
      toast({ title: "Cart is empty", variant: "destructive" });
      return;
    }
    setCheckingOut(true);
    try {
      const payload = lines.map((l) => ({
        supplierPartId: l.supplierPartId,
        itemName: l.name,
        description: l.description,
        quantity: l.quantity,
        unit: l.unit || "EA",
        unitPrice: Number(l.unitPrice),
        inventoryItemId: l.inventoryItemId,
        category: l.category,
      }));
      await punchoutApi.saveCart(sessionToken, payload);
      const result = await punchoutApi.orderMessage({
        sessionToken,
        lines: payload,
      });
      setDone({
        requisitionNumber: result.requisitionNumber,
        redirectUrl: result.redirectUrl,
      });
      toast({
        title: "Draft requisition created",
        description: result.requisitionNumber,
      });
    } catch (err) {
      toast({
        title: "Checkout failed",
        description: err instanceof Error ? err.message : "Could not create requisition",
        variant: "destructive",
      });
    } finally {
      setCheckingOut(false);
    }
  }

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-50">
        <Loader2 className="h-6 w-6 animate-spin text-gray-400" />
      </div>
    );
  }

  if (done) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-50 p-6">
        <div className="max-w-md w-full border border-gray-200 rounded bg-white p-6 text-center space-y-4">
          <CheckCircle2 className="h-10 w-10 text-emerald-600 mx-auto" />
          <div>
            <h1 className="text-lg font-semibold text-gray-900">Cart returned</h1>
            <p className="text-xs text-gray-500 mt-1">
              Draft requisition <span className="font-mono font-medium">{done.requisitionNumber}</span> was created from this punchout session.
            </p>
          </div>
          <Button
            className="w-full h-9 text-xs"
            onClick={() => {
              if (done.redirectUrl.startsWith("http")) {
                window.location.href = done.redirectUrl;
              } else {
                router.push(done.redirectUrl || "/requisitions");
              }
            }}
          >
            Continue to requisitions
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-gray-50">
      <header className="border-b border-gray-200 bg-white">
        <div className="max-w-4xl mx-auto px-4 py-4 flex items-center justify-between gap-3">
          <div>
            <p className="text-[10px] uppercase tracking-wide text-gray-400">Hosted punchout catalog</p>
            <h1 className="text-sm font-semibold text-gray-900">Shop & return cart</h1>
          </div>
          <div className="text-right">
            <p className="text-[10px] text-gray-400 flex items-center gap-1 justify-end">
              <ShoppingCart className="h-3 w-3" /> {lines.length} line{lines.length !== 1 ? "s" : ""}
            </p>
            <p className="text-sm font-semibold text-gray-900">{formatMoney(total)}</p>
          </div>
        </div>
      </header>

      <main className="max-w-4xl mx-auto px-4 py-6 space-y-3">
        {catalog.length === 0 ? (
          <p className="text-xs text-gray-500 text-center py-12">No catalog items available.</p>
        ) : (
          catalog.map((item) => {
            const qty = cart[item.supplierPartId]?.quantity || 0;
            return (
              <div key={item.supplierPartId} className="border border-gray-200 rounded bg-white px-4 py-3 flex items-center gap-4">
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-medium text-gray-900">{item.name}</p>
                  <p className="text-[10px] text-gray-400 font-mono">{item.supplierPartId}</p>
                  {item.description && <p className="text-[11px] text-gray-500 mt-0.5">{item.description}</p>}
                </div>
                <div className="text-right shrink-0">
                  <p className="text-xs font-semibold text-gray-900">
                    {formatMoney(item.unitPrice, item.currency)}
                    <span className="text-[10px] font-normal text-gray-400"> / {item.unit || "EA"}</span>
                  </p>
                  {item.category && (
                    <p className="text-[10px] text-gray-400">{item.category}</p>
                  )}
                </div>
                <Input
                  type="number"
                  min={0}
                  className="h-8 w-16 text-xs"
                  value={qty || ""}
                  placeholder="0"
                  onChange={(e) => setQty(item, parseInt(e.target.value || "0", 10) || 0)}
                />
              </div>
            );
          })
        )}

        <div className="sticky bottom-4 pt-2">
          <Button
            className="w-full h-10 text-xs"
            disabled={checkingOut || lines.length === 0}
            onClick={checkout}
          >
            {checkingOut && <Loader2 className="mr-2 h-3.5 w-3.5 animate-spin" />}
            Return cart · {formatMoney(total)}
          </Button>
        </div>
      </main>
    </div>
  );
}
