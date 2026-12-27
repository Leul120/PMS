"use client";

import {
  MapPin,
  ScrollText,
  ArrowLeftRight,
  Package,
  Waves,
  ClipboardCheck,
  Layers,
  Boxes,
  Lock,
  Truck,
  Tag,
  Undo2,
  Settings2,
  DollarSign,
  BarChart3,
  Inbox,
  ScanLine,
} from "lucide-react";

export type OpsTabId =
  | "locations"
  | "movements"
  | "transfers"
  | "warehouse"
  | "waves"
  | "counts"
  | "lots"
  | "kits"
  | "reservations"
  | "on-order"
  | "attributes"
  | "returns"
  | "config"
  | "valuation"
  | "reports"
  | "approvals"
  | "outbox"
  | "rf-hu";

export type OpsTabDef = {
  id: OpsTabId;
  label: string;
  icon: React.ElementType;
  /** Inventory config module gate; omit = always shown */
  module?: string;
};

/** Single source for warehouse-ops tab chrome (order + labels). */
export const OPS_TABS: OpsTabDef[] = [
  { id: "locations", label: "Locations", icon: MapPin },
  { id: "movements", label: "Movements", icon: ScrollText },
  { id: "transfers", label: "Transfers", icon: ArrowLeftRight, module: "TRANSFERS" },
  { id: "warehouse", label: "Warehouse", icon: Package, module: "WAREHOUSE" },
  { id: "waves", label: "Waves & packs", icon: Waves, module: "WAREHOUSE" },
  { id: "counts", label: "Counts", icon: ClipboardCheck, module: "CYCLE_COUNTS" },
  { id: "lots", label: "Lots", icon: Layers, module: "LOT_TRACKING" },
  { id: "kits", label: "Kits", icon: Boxes, module: "KITS" },
  { id: "reservations", label: "Reservations", icon: Lock, module: "RESERVATIONS" },
  { id: "on-order", label: "On order", icon: Truck },
  { id: "attributes", label: "Attributes", icon: Tag, module: "ATTRIBUTES" },
  { id: "returns", label: "Returns / RMA", icon: Undo2, module: "RETURNS" },
  { id: "config", label: "Config", icon: Settings2 },
  { id: "valuation", label: "Valuation", icon: DollarSign },
  { id: "reports", label: "Reports", icon: BarChart3, module: "REPORTS" },
  { id: "approvals", label: "Approvals", icon: ClipboardCheck },
  { id: "outbox", label: "Outbox", icon: Inbox },
  { id: "rf-hu", label: "RF / HU", icon: ScanLine, module: "WAREHOUSE" },
];
