"use client";

import { useEffect, useState } from "react";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useToast } from "@/hooks/use-toast";
import { inventoryApi } from "@/lib/api";
import { Loader2 } from "lucide-react";

export type InventoryDialogItem = {
  id: string;
  sku: string;
  name: string;
  description?: string;
  quantity: number;
  minStock: number;
  maxStock: number;
  reorderPoint?: number | null;
  reorderQuantity?: number | null;
  unit: string;
  location: string;
  locationId?: number | null;
  category?: string;
  barcode?: string | null;
  itemType?: string;
  trackingMode?: string;
};

interface InventoryDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onSuccess: () => void;
  item?: InventoryDialogItem | null;
}

const emptyForm = {
  itemCode: "",
  barcode: "",
  name: "",
  description: "",
  quantity: "0",
  minStock: "0",
  maxStock: "100",
  reorderPoint: "",
  reorderQuantity: "",
  unit: "pcs",
  location: "",
  locationId: "",
  category: "",
  itemType: "STOCK",
  trackingMode: "NONE",
};

export function InventoryDialog({ open, onOpenChange, onSuccess, item }: InventoryDialogProps) {
  const { toast } = useToast();
  const isEdit = !!item;
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [locations, setLocations] = useState<any[]>([]);
  const [formData, setFormData] = useState(emptyForm);

  useEffect(() => {
    if (!open) return;
    inventoryApi.listLocations(true).then((data) => {
      setLocations(Array.isArray(data) ? data : []);
    }).catch(() => setLocations([]));

    if (item) {
      setFormData({
        itemCode: item.sku || "",
        barcode: item.barcode || "",
        name: item.name || "",
        description: item.description || "",
        quantity: String(item.quantity ?? 0),
        minStock: String(item.minStock ?? 0),
        maxStock: String(item.maxStock ?? 100),
        reorderPoint: item.reorderPoint != null ? String(item.reorderPoint) : "",
        reorderQuantity: item.reorderQuantity != null ? String(item.reorderQuantity) : "",
        unit: item.unit || "pcs",
        location: item.location || "",
        locationId: item.locationId != null ? String(item.locationId) : "",
        category: item.category || "",
        itemType: item.itemType || "STOCK",
        trackingMode: item.trackingMode || "NONE",
      });
    } else {
      setFormData(emptyForm);
    }
  }, [open, item]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSubmitting(true);
    try {
      const locationId = formData.locationId ? Number(formData.locationId) : undefined;
      const selectedLoc = locations.find((l) => String(l.id) === formData.locationId);
      const payload = {
        itemCode: formData.itemCode.trim(),
        barcode: formData.barcode.trim() || undefined,
        name: formData.name.trim(),
        description: formData.description.trim() || undefined,
        minStock: parseInt(formData.minStock) || 0,
        maxStock: parseInt(formData.maxStock) || 1,
        reorderPoint: formData.reorderPoint ? parseInt(formData.reorderPoint) : undefined,
        reorderQuantity: formData.reorderQuantity ? parseInt(formData.reorderQuantity) : undefined,
        unit: formData.unit || undefined,
        location: selectedLoc?.name || formData.location || undefined,
        locationId,
        category: formData.category.trim() || undefined,
        itemType: formData.itemType,
        trackingMode: formData.trackingMode,
        baseUom: formData.unit || undefined,
      };

      if (isEdit && item) {
        await inventoryApi.update(item.id, {
          ...payload,
          barcode: formData.barcode.trim(),
        });
        toast({ title: "Item updated", description: `${formData.name} saved.` });
      } else {
        await inventoryApi.create({
          ...payload,
          quantity: parseInt(formData.quantity) || 0,
        });
        toast({ title: "Item added", description: `${formData.name} has been added to inventory.` });
      }
      onSuccess();
      onOpenChange(false);
    } catch (error) {
      toast({
        title: "Error",
        description: error instanceof Error ? error.message : "Failed to save item",
        variant: "destructive",
      });
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-[520px] rounded max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="text-sm font-semibold">
            {isEdit ? "Edit Inventory Item" : "Add Inventory Item"}
          </DialogTitle>
          <DialogDescription className="text-xs">
            {isEdit
              ? "Update item master data. Use Adjust Stock to change quantity."
              : "Add a new item and set stock thresholds to trigger alerts."}
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit} className="space-y-3">
          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label htmlFor="itemCode" className="text-xs font-medium">Item Code *</Label>
              <Input
                id="itemCode"
                value={formData.itemCode}
                onChange={(e) => setFormData({ ...formData, itemCode: e.target.value })}
                placeholder="INV-001"
                required
                disabled={isEdit}
                className="h-8 text-xs border-gray-200 font-mono"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="barcode" className="text-xs font-medium">Barcode</Label>
              <Input
                id="barcode"
                value={formData.barcode}
                onChange={(e) => setFormData({ ...formData, barcode: e.target.value })}
                placeholder="Scan or type barcode"
                className="h-8 text-xs border-gray-200 font-mono"
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="name" className="text-xs font-medium">Item Name *</Label>
            <Input
              id="name"
              value={formData.name}
              onChange={(e) => setFormData({ ...formData, name: e.target.value })}
              placeholder="Enter item name"
              required
              className="h-8 text-xs border-gray-200"
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="description" className="text-xs font-medium">Description</Label>
            <Input
              id="description"
              value={formData.description}
              onChange={(e) => setFormData({ ...formData, description: e.target.value })}
              placeholder="Brief description (optional)"
              className="h-8 text-xs border-gray-200"
            />
          </div>

          <div className="grid grid-cols-3 gap-3">
            {!isEdit && (
              <div className="space-y-1.5">
                <Label htmlFor="quantity" className="text-xs font-medium">Qty *</Label>
                <Input
                  id="quantity"
                  type="number"
                  value={formData.quantity}
                  onChange={(e) => setFormData({ ...formData, quantity: e.target.value })}
                  placeholder="0"
                  required
                  className="h-8 text-xs border-gray-200"
                />
              </div>
            )}
            <div className="space-y-1.5">
              <Label htmlFor="minStock" className="text-xs font-medium">Min Stock</Label>
              <Input
                id="minStock"
                type="number"
                value={formData.minStock}
                onChange={(e) => setFormData({ ...formData, minStock: e.target.value })}
                placeholder="0"
                className="h-8 text-xs border-gray-200"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="maxStock" className="text-xs font-medium">Max Stock</Label>
              <Input
                id="maxStock"
                type="number"
                value={formData.maxStock}
                onChange={(e) => setFormData({ ...formData, maxStock: e.target.value })}
                placeholder="100"
                className="h-8 text-xs border-gray-200"
              />
            </div>
          </div>
          {!isEdit && (
            <p className="text-[10px] text-gray-400 -mt-1">Items below Min Stock will trigger a low-stock alert.</p>
          )}

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label htmlFor="reorderPoint" className="text-xs font-medium">Reorder Point</Label>
              <Input
                id="reorderPoint"
                type="number"
                value={formData.reorderPoint}
                onChange={(e) => setFormData({ ...formData, reorderPoint: e.target.value })}
                placeholder="Optional"
                className="h-8 text-xs border-gray-200"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="reorderQuantity" className="text-xs font-medium">Reorder Qty</Label>
              <Input
                id="reorderQuantity"
                type="number"
                value={formData.reorderQuantity}
                onChange={(e) => setFormData({ ...formData, reorderQuantity: e.target.value })}
                placeholder="Optional"
                className="h-8 text-xs border-gray-200"
              />
            </div>
          </div>
          <p className="text-[10px] text-gray-400 -mt-1">
            Used by the reorder-point low-stock strategy and reorder report.
          </p>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label htmlFor="unit" className="text-xs font-medium">Unit</Label>
              <Input
                id="unit"
                value={formData.unit}
                onChange={(e) => setFormData({ ...formData, unit: e.target.value })}
                placeholder="pcs, kg, boxes…"
                className="h-8 text-xs border-gray-200"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="category" className="text-xs font-medium">Category</Label>
              <Input
                id="category"
                value={formData.category}
                onChange={(e) => setFormData({ ...formData, category: e.target.value })}
                placeholder="Office, IT…"
                className="h-8 text-xs border-gray-200"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label className="text-xs font-medium">Item type</Label>
              <Select
                value={formData.itemType}
                onValueChange={(v) => setFormData({ ...formData, itemType: v })}
              >
                <SelectTrigger className="h-8 text-xs">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {["STOCK", "SERVICE", "KIT", "ASSET"].map((t) => (
                    <SelectItem key={t} value={t}>{t}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1.5">
              <Label className="text-xs font-medium">Tracking</Label>
              <Select
                value={formData.trackingMode}
                onValueChange={(v) => setFormData({ ...formData, trackingMode: v })}
              >
                <SelectTrigger className="h-8 text-xs">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {["NONE", "LOT", "SERIAL", "BATCH"].map((t) => (
                    <SelectItem key={t} value={t}>{t}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>

          <div className="space-y-1.5">
            <Label className="text-xs font-medium">Default location</Label>
            <Select
              value={formData.locationId || "__none__"}
              onValueChange={(v) =>
                setFormData({
                  ...formData,
                  locationId: v === "__none__" ? "" : v,
                  location: v === "__none__"
                    ? ""
                    : locations.find((l) => String(l.id) === v)?.name || "",
                })
              }
            >
              <SelectTrigger className="h-8 text-xs">
                <SelectValue placeholder="Select location…" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="__none__">None</SelectItem>
                {locations.map((l) => (
                  <SelectItem key={l.id} value={String(l.id)}>
                    {l.code} — {l.name}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          <DialogFooter className="pt-1">
            <Button type="button" variant="outline" size="sm" className="h-8 text-xs" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" size="sm" className="h-8 text-xs" disabled={isSubmitting}>
              {isSubmitting && <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />}
              {isEdit ? "Save changes" : "Add Item"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
