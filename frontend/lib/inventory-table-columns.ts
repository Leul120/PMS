export type TableColumnDef = {
  id: string;
  label: string;
  /** Locked columns cannot be hidden */
  required?: boolean;
  /** Optional group for the customizer UI */
  group?: string;
};

export type TableColumnPrefs = {
  visible: string[];
  order: string[];
};

export const CATALOG_COLUMNS: TableColumnDef[] = [
  { id: "name", label: "Item", required: true, group: "Core" },
  { id: "sku", label: "SKU", group: "Core" },
  { id: "barcode", label: "Barcode", group: "Core" },
  { id: "category", label: "Category", group: "Core" },
  { id: "quantity", label: "Quantity", group: "Stock" },
  { id: "minStock", label: "Min stock", group: "Stock" },
  { id: "maxStock", label: "Max stock", group: "Stock" },
  { id: "reserved", label: "Reserved", group: "Stock" },
  { id: "available", label: "Available", group: "Stock" },
  { id: "onOrder", label: "On order", group: "Stock" },
  { id: "projected", label: "Projected", group: "Stock" },
  { id: "unit", label: "Unit", group: "Core" },
  { id: "location", label: "Location", group: "Core" },
  { id: "itemType", label: "Item type", group: "Tracking" },
  { id: "trackingMode", label: "Tracking", group: "Tracking" },
  { id: "status", label: "Status", group: "Stock" },
  { id: "updated", label: "Last updated", group: "Meta" },
  { id: "actions", label: "Action", group: "Meta" },
];

export const MOVEMENT_COLUMNS: TableColumnDef[] = [
  { id: "when", label: "When", required: true },
  { id: "type", label: "Type" },
  { id: "sku", label: "SKU" },
  { id: "delta", label: "Δ Qty" },
  { id: "onHand", label: "On-hand" },
  { id: "location", label: "Location" },
  { id: "unitCost", label: "Unit cost" },
  { id: "notes", label: "Notes" },
];

export const LOCATION_COLUMNS: TableColumnDef[] = [
  { id: "code", label: "Code", required: true },
  { id: "name", label: "Name" },
  { id: "type", label: "Type" },
  { id: "active", label: "Active" },
  { id: "actions", label: "Actions" },
];

export const TRANSFER_COLUMNS: TableColumnDef[] = [
  { id: "number", label: "Number", required: true },
  { id: "route", label: "From → To" },
  { id: "status", label: "Status" },
  { id: "completed", label: "Completed" },
  { id: "actions", label: "Actions" },
];

export const RESERVATION_COLUMNS: TableColumnDef[] = [
  { id: "id", label: "ID", required: true },
  { id: "sku", label: "SKU" },
  { id: "qty", label: "Qty" },
  { id: "ref", label: "Reference" },
  { id: "status", label: "Status" },
  { id: "created", label: "Created" },
  { id: "actions", label: "Actions" },
];

export const VALUATION_COLUMNS: TableColumnDef[] = [
  { id: "sku", label: "SKU", required: true },
  { id: "name", label: "Name" },
  { id: "qty", label: "Qty" },
  { id: "unitCost", label: "Unit cost" },
  { id: "value", label: "Value" },
  { id: "basis", label: "Basis" },
];

export const LOCATION_STOCK_COLUMNS: TableColumnDef[] = [
  { id: "sku", label: "SKU", required: true },
  { id: "onHand", label: "On hand" },
  { id: "reserved", label: "Reserved" },
  { id: "available", label: "Available" },
];

export function defaultPrefs(defs: TableColumnDef[]): TableColumnPrefs {
  const ids = defs.map((d) => d.id);
  return { visible: [...ids], order: [...ids] };
}

export function resolveColumns(
  defs: TableColumnDef[],
  prefs?: TableColumnPrefs | null
): TableColumnDef[] {
  const defaults = defaultPrefs(defs);
  const order = prefs?.order?.length ? prefs.order : defaults.order;
  const visibleSet = new Set(prefs?.visible?.length ? prefs.visible : defaults.visible);

  // Keep required columns visible
  defs.filter((d) => d.required).forEach((d) => visibleSet.add(d.id));

  const byId = new Map(defs.map((d) => [d.id, d]));
  const ordered: TableColumnDef[] = [];
  for (const id of order) {
    const def = byId.get(id);
    if (def && visibleSet.has(id)) ordered.push(def);
  }
  // Append any new defs not in saved order
  for (const def of defs) {
    if (visibleSet.has(def.id) && !ordered.find((c) => c.id === def.id)) {
      ordered.push(def);
    }
  }
  return ordered;
}

export function toggleColumnVisible(
  defs: TableColumnDef[],
  prefs: TableColumnPrefs,
  columnId: string,
  visible: boolean
): TableColumnPrefs {
  const def = defs.find((d) => d.id === columnId);
  if (def?.required && !visible) return prefs;
  const set = new Set(prefs.visible);
  if (visible) set.add(columnId);
  else set.delete(columnId);
  const order = prefs.order.includes(columnId)
    ? prefs.order
    : [...prefs.order, columnId];
  return { visible: Array.from(set), order };
}

export function moveColumn(
  prefs: TableColumnPrefs,
  columnId: string,
  direction: "up" | "down"
): TableColumnPrefs {
  const order = [...prefs.order];
  const idx = order.indexOf(columnId);
  if (idx < 0) return prefs;
  const swap = direction === "up" ? idx - 1 : idx + 1;
  if (swap < 0 || swap >= order.length) return prefs;
  [order[idx], order[swap]] = [order[swap], order[idx]];
  return { ...prefs, order };
}
