"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { DashboardLayout } from "@/components/dashboard-layout";
import { RequireAccess } from "@/components/require-role";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useToast } from "@/hooks/use-toast";
import { useTableColumns } from "@/hooks/use-table-columns";
import { inventoryApi, requisitionApi } from "@/lib/api";
import { ColumnCustomizer } from "@/components/column-customizer";
import {
  LOCATION_COLUMNS,
  MOVEMENT_COLUMNS,
  TRANSFER_COLUMNS,
  VALUATION_COLUMNS,
  LOCATION_STOCK_COLUMNS,
  RESERVATION_COLUMNS,
} from "@/lib/inventory-table-columns";
import {
  ArrowLeft,
  Loader2,
  MapPin,
  ArrowLeftRight,
  ScrollText,
  Settings2,
  DollarSign,
  Plus,
  Package,
  Search,
  ClipboardCheck,
  Layers,
  Boxes,
  Pencil,
  Ban,
  Lock,
  Undo2,
  BarChart3,
  Tag,
  Waves,
  Truck,
  Inbox,
  ScanLine,
} from "lucide-react";

const INVENTORY_MODULES = [
  { key: "RESERVATIONS", label: "Reservations" },
  { key: "LOT_TRACKING", label: "Lot tracking" },
  { key: "SERIAL_TRACKING", label: "Serial tracking" },
  { key: "TRANSFERS", label: "Transfers" },
  { key: "CYCLE_COUNTS", label: "Cycle counts" },
  { key: "ATTRIBUTES", label: "Custom attributes" },
  { key: "KITS", label: "Kits / BOM" },
  { key: "WAREHOUSE", label: "Warehouse ops" },
  { key: "RETURNS", label: "Returns / RMA" },
  { key: "REPORTS", label: "Reports" },
];

const REPORT_COLUMNS: Record<string, { id: string; label: string }[]> = {
  aging: [
    { id: "sku", label: "SKU" },
    { id: "name", label: "Name" },
    { id: "quantity", label: "Qty" },
    { id: "available", label: "Available" },
    { id: "daysSinceMovement", label: "Days idle" },
  ],
  abc: [
    { id: "sku", label: "SKU" },
    { id: "name", label: "Name" },
    { id: "quantity", label: "Qty" },
    { id: "abcClass", label: "Class" },
    { id: "annualUsage", label: "Annual usage" },
    { id: "valueShare", label: "Value share" },
  ],
  "dead-stock": [
    { id: "sku", label: "SKU" },
    { id: "name", label: "Name" },
    { id: "quantity", label: "Qty" },
    { id: "available", label: "Available" },
    { id: "daysSinceMovement", label: "Days idle" },
  ],
  reorder: [
    { id: "sku", label: "SKU" },
    { id: "name", label: "Name" },
    { id: "available", label: "Available" },
    { id: "onOrder", label: "On order" },
    { id: "projectedAvailable", label: "Projected" },
    { id: "reorderPoint", label: "Reorder pt" },
    { id: "safetyStock", label: "Safety" },
    { id: "suggestedOrderQty", label: "Suggested" },
    { id: "reason", label: "Reason" },
  ],
};

function moduleOn(config: any, key: string) {
  const mods: string[] = config?.enabledModules || [];
  if (!mods.length) return true;
  return mods.includes(key);
}

export default function InventoryOpsPage() {
  const { toast } = useToast();
  const [tab, setTab] = useState("locations");
  const [loading, setLoading] = useState(false);

  const locCols = useTableColumns("ops-locations", LOCATION_COLUMNS);
  const movCols = useTableColumns("ops-movements", MOVEMENT_COLUMNS);
  const xferCols = useTableColumns("ops-transfers", TRANSFER_COLUMNS);
  const valCols = useTableColumns("ops-valuation", VALUATION_COLUMNS);
  const stockCols = useTableColumns("ops-location-stock", LOCATION_STOCK_COLUMNS);
  const resCols = useTableColumns("ops-reservations", RESERVATION_COLUMNS);

  const [locations, setLocations] = useState<any[]>([]);
  const [locForm, setLocForm] = useState({
    code: "",
    name: "",
    type: "WAREHOUSE",
    address: "",
    aisle: "",
    bay: "",
    pickSequence: "",
  });
  const [editingLocId, setEditingLocId] = useState<number | null>(null);

  const [movements, setMovements] = useState<any[]>([]);
  const [movementFilter, setMovementFilter] = useState("");

  const [transfers, setTransfers] = useState<any[]>([]);
  const [items, setItems] = useState<any[]>([]);
  const [xfer, setXfer] = useState({
    fromLocationId: "",
    toLocationId: "",
    itemCode: "",
    quantity: "1",
    notes: "",
  });

  const [config, setConfig] = useState<any>(null);
  const [valuation, setValuation] = useState<any>(null);

  const [scanCode, setScanCode] = useState("");
  const [lookup, setLookup] = useState<any>(null);
  const [whReceive, setWhReceive] = useState({
    itemCode: "",
    quantity: "1",
    locationId: "",
    lotNumber: "",
    expiryDate: "",
    unitCost: "",
    notes: "",
    supplyLineId: "",
    quarantine: false,
  });
  const [whPutaway, setWhPutaway] = useState({
    itemCode: "",
    quantity: "1",
    fromLocationId: "",
    toLocationId: "",
    lotNumber: "",
    serialNumbers: "",
    notes: "",
  });
  const [whPick, setWhPick] = useState({
    itemCode: "",
    quantity: "1",
    locationId: "",
    notes: "",
  });
  const [locationStock, setLocationStock] = useState<any[]>([]);
  const [stockLocationId, setStockLocationId] = useState("");

  const [cycleCounts, setCycleCounts] = useState<any[]>([]);
  const [cycleLocationId, setCycleLocationId] = useState("");
  const [activeCountId, setActiveCountId] = useState<number | null>(null);
  const [cycleLines, setCycleLines] = useState<any[]>([]);
  const [countedMap, setCountedMap] = useState<Record<string, string>>({});
  const [cycleLotMap, setCycleLotMap] = useState<Record<string, string>>({});
  const [cycleSerialMap, setCycleSerialMap] = useState<Record<string, string>>({});

  const [lots, setLots] = useState<any[]>([]);
  const [expiringLots, setExpiringLots] = useState<any[]>([]);
  const [serials, setSerials] = useState<any[]>([]);
  const [traceQuery, setTraceQuery] = useState({ lotNumber: "", serial: "" });
  const [traceResult, setTraceResult] = useState<any>(null);

  const [kitItemId, setKitItemId] = useState("");
  const [kitBom, setKitBom] = useState<any[]>([]);
  const [kitAssembleQty, setKitAssembleQty] = useState("1");
  const [bomDraft, setBomDraft] = useState({ componentItemCode: "", quantityPerKit: "1" });

  const [reservations, setReservations] = useState<any[]>([]);
  const [resStatusFilter, setResStatusFilter] = useState("ACTIVE");
  const [resForm, setResForm] = useState({ itemCode: "", quantity: "1", locationId: "" });
  const [onOrderLines, setOnOrderLines] = useState<any[]>([]);

  const [returns, setReturns] = useState<any[]>([]);
  const [returnForm, setReturnForm] = useState({
    itemCode: "",
    quantity: "1",
    reasonCode: "",
    referenceType: "MANUAL",
    referenceId: "",
  });

  const [reportType, setReportType] = useState<"aging" | "abc" | "dead-stock" | "reorder">("reorder");
  const [reportData, setReportData] = useState<any>(null);
  const [reportLoading, setReportLoading] = useState(false);
  const [replenishment, setReplenishment] = useState<any[]>([]);
  const [replenishBusy, setReplenishBusy] = useState(false);

  const [attributeDefs, setAttributeDefs] = useState<any[]>([]);
  const [attrForm, setAttrForm] = useState({
    attrKey: "",
    label: "",
    dataType: "STRING",
    required: false,
    options: "",
  });
  const [attrItemId, setAttrItemId] = useState("");
  const [itemAttrValues, setItemAttrValues] = useState<Record<string, string>>({});
  const [uomConversions, setUomConversions] = useState<any[]>([]);
  const [reasonCodes, setReasonCodes] = useState<any[]>([]);
  const [uomForm, setUomForm] = useState({
    itemId: "",
    fromUom: "CASE",
    toUom: "EA",
    factor: "12",
  });
  const [reasonForm, setReasonForm] = useState({
    code: "",
    label: "",
    movementTypes: "ADJUST,ISSUE,RETURN",
  });

  const [waves, setWaves] = useState<any[]>([]);
  const [packs, setPacks] = useState<any[]>([]);
  const [waveForm, setWaveForm] = useState({
    itemCode: "",
    quantity: "1",
    locationId: "",
    fromLocationId: "",
  });
  const [waveDraftLines, setWaveDraftLines] = useState<
    { itemCode: string; quantity: number; locationId?: number }[]
  >([]);
  const [activeWaveId, setActiveWaveId] = useState<number | null>(null);
  const [waveLines, setWaveLines] = useState<any[]>([]);
  const [activePackId, setActivePackId] = useState<number | null>(null);
  const [packLines, setPackLines] = useState<any[]>([]);
  const [packScan, setPackScan] = useState("");
  const [putawayCode, setPutawayCode] = useState("");
  const [putawaySuggestion, setPutawaySuggestion] = useState<any>(null);

  const [pendingAdjs, setPendingAdjs] = useState<any[]>([]);
  const [pendingAdjCount, setPendingAdjCount] = useState(0);
  const [pendingAdjFilter, setPendingAdjFilter] = useState("PENDING");
  const [pendingAdjLoading, setPendingAdjLoading] = useState(false);

  const [outboxCounts, setOutboxCounts] = useState<Record<string, number>>({});
  const [outboxEvents, setOutboxEvents] = useState<any[]>([]);
  const [outboxStatusFilter, setOutboxStatusFilter] = useState("FAILED");

  const [handlingUnits, setHandlingUnits] = useState<any[]>([]);
  const [huForm, setHuForm] = useState({
    huCode: "",
    type: "CARTON",
    locationId: "",
    packOrderId: "",
    carrierCode: "",
    trackingNumber: "",
  });
  const [rfForm, setRfForm] = useState({
    locationCode: "",
    itemCode: "",
    barcode: "",
    quantity: "1",
    packId: "",
    taskId: "",
  });
  const [rfResult, setRfResult] = useState<any>(null);

  const loadLocations = useCallback(async () => {
    const data = await inventoryApi.listLocations(false);
    setLocations(Array.isArray(data) ? data : []);
  }, []);

  const loadMovements = useCallback(async () => {
    const data = await inventoryApi.listMovements({
      page: 0,
      size: 50,
      itemCode: movementFilter || undefined,
    });
    setMovements(data?.content || (Array.isArray(data) ? data : []));
  }, [movementFilter]);

  const loadTransfers = useCallback(async () => {
    const data = await inventoryApi.listTransfers();
    setTransfers(Array.isArray(data) ? data : []);
  }, []);

  const loadItems = useCallback(async () => {
    const page = await inventoryApi.getAll({ page: 0, size: 200 });
    setItems(page?.content || []);
  }, []);

  const loadConfig = useCallback(async () => {
    setConfig(await inventoryApi.getConfig());
  }, []);

  const loadValuation = useCallback(async () => {
    setValuation(await inventoryApi.valuationReport());
  }, []);

  const loadCycleCounts = useCallback(async () => {
    const data = await inventoryApi.listCycleCounts();
    setCycleCounts(Array.isArray(data) ? data : []);
  }, []);

  const loadLots = useCallback(async () => {
    const [all, exp, ser] = await Promise.all([
      inventoryApi.listLots(),
      inventoryApi.listExpiringLots(30),
      inventoryApi.listSerials().catch(() => []),
    ]);
    setLots(Array.isArray(all) ? all : []);
    setExpiringLots(Array.isArray(exp) ? exp : []);
    setSerials(Array.isArray(ser) ? ser : []);
  }, []);

  const loadReservations = useCallback(async () => {
    const status = resStatusFilter === "ALL" ? undefined : resStatusFilter;
    const data = await inventoryApi.listReservations(status);
    setReservations(Array.isArray(data) ? data : []);
  }, [resStatusFilter]);

  const loadOnOrder = useCallback(async () => {
    const data = await inventoryApi.listOnOrderLines();
    setOnOrderLines(Array.isArray(data) ? data : []);
  }, []);

  const loadReturns = useCallback(async () => {
    const data = await inventoryApi.listReturns();
    setReturns(Array.isArray(data) ? data : []);
  }, []);

  const loadAttributeDefs = useCallback(async () => {
    const data = await inventoryApi.listAttributes("ITEM");
    setAttributeDefs(Array.isArray(data) ? data : []);
  }, []);

  const loadUomAndReasons = useCallback(async () => {
    const [uoms, reasons] = await Promise.all([
      inventoryApi.listUomConversions().catch(() => []),
      inventoryApi.listReasonCodes().catch(() => []),
    ]);
    setUomConversions(Array.isArray(uoms) ? uoms : []);
    setReasonCodes(Array.isArray(reasons) ? reasons : []);
  }, []);

  const loadWaves = useCallback(async () => {
    const data = await inventoryApi.listWaves();
    setWaves(Array.isArray(data) ? data : []);
  }, []);

  const loadPacks = useCallback(async () => {
    const data = await inventoryApi.listPacks();
    setPacks(Array.isArray(data) ? data : []);
  }, []);

  const loadPendingAdjustments = useCallback(async () => {
    setPendingAdjLoading(true);
    try {
      const [list, countResp] = await Promise.all([
        inventoryApi.listPendingAdjustments({ status: pendingAdjFilter }),
        inventoryApi.countPendingAdjustments(),
      ]);
      setPendingAdjs(list?.content ?? []);
      setPendingAdjCount(countResp?.count ?? 0);
    } finally {
      setPendingAdjLoading(false);
    }
  }, [pendingAdjFilter]);

  const loadOutbox = useCallback(async () => {
    const [counts, events] = await Promise.all([
      inventoryApi.outboxCounts(),
      inventoryApi.listOutbox(outboxStatusFilter),
    ]);
    setOutboxCounts(counts && typeof counts === "object" ? counts : {});
    setOutboxEvents(Array.isArray(events) ? events : []);
  }, [outboxStatusFilter]);

  const loadHandlingUnits = useCallback(async () => {
    const data = await inventoryApi.listHandlingUnits();
    setHandlingUnits(Array.isArray(data) ? data : []);
  }, []);

  useEffect(() => {
    inventoryApi.getConfig().then(setConfig).catch(() => {});
  }, []);

  useEffect(() => {
    setLoading(true);
    const run = async () => {
      try {
        if (tab === "locations") await loadLocations();
        if (tab === "movements") await loadMovements();
        if (tab === "transfers") {
          await Promise.all([loadTransfers(), loadLocations(), loadItems()]);
        }
        if (tab === "warehouse") {
          await Promise.all([loadLocations(), loadItems(), loadOnOrder()]);
        }
        if (tab === "counts") {
          await Promise.all([loadCycleCounts(), loadLocations()]);
        }
        if (tab === "lots") await loadLots();
        if (tab === "kits") await loadItems();
        if (tab === "reservations") {
          await Promise.all([loadReservations(), loadItems(), loadLocations()]);
        }
        if (tab === "on-order") await loadOnOrder();
        if (tab === "config") {
          await Promise.all([loadConfig(), loadLocations()]);
        }
        if (tab === "valuation") await loadValuation();
        if (tab === "returns") {
          await Promise.all([loadReturns(), loadItems()]);
        }
        if (tab === "attributes") {
          await Promise.all([loadAttributeDefs(), loadItems(), loadUomAndReasons()]);
        }
        if (tab === "waves") {
          await Promise.all([loadWaves(), loadPacks(), loadItems()]);
        }
        if (tab === "reports") {
          await Promise.all([loadReport("reorder"), loadReplenishment(), loadItems()]);
        }
        if (tab === "approvals") await loadPendingAdjustments();
        if (tab === "outbox") await loadOutbox();
        if (tab === "rf-hu") {
          await Promise.all([loadHandlingUnits(), loadLocations(), loadPacks()]);
        }
      } catch (e) {
        toast({
          title: "Error",
          description: e instanceof Error ? e.message : "Failed to load",
          variant: "destructive",
        });
      } finally {
        setLoading(false);
      }
    };
    run();
  }, [
    tab,
    loadLocations,
    loadMovements,
    loadTransfers,
    loadItems,
    loadConfig,
    loadValuation,
    loadCycleCounts,
    loadLots,
    loadReservations,
    loadReturns,
    loadOnOrder,
    loadAttributeDefs,
    loadUomAndReasons,
    loadWaves,
    loadPacks,
    loadPendingAdjustments,
    loadOutbox,
    loadHandlingUnits,
    toast,
  ]);

  async function startCycleCount() {
    try {
      const created: any = await inventoryApi.createCycleCount({
        locationId: Number(cycleLocationId),
      });
      toast({ title: `Cycle count #${created.id} opened` });
      await loadCycleCounts();
      await openCycleCount(Number(created.id));
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Create failed",
        variant: "destructive",
      });
    }
  }

  async function openCycleCount(id: number) {
    try {
      setActiveCountId(id);
      const lines = await inventoryApi.getCycleCountLines(id);
      setCycleLines(Array.isArray(lines) ? lines : []);
      const map: Record<string, string> = {};
      for (const line of lines || []) {
        map[String(line.id)] =
          line.countedQuantity != null ? String(line.countedQuantity) : "";
      }
      setCountedMap(map);
      const lots: Record<string, string> = {};
      const serials: Record<string, string> = {};
      for (const line of lines || []) {
        if (line.lotNumber) lots[String(line.id)] = line.lotNumber;
        if (line.serialNumber) serials[String(line.id)] = line.serialNumber;
      }
      setCycleLotMap(lots);
      setCycleSerialMap(serials);
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Failed to load lines",
        variant: "destructive",
      });
    }
  }

  async function submitCycleCount() {
    if (!activeCountId) return;
    try {
      const lines = Object.entries(countedMap)
        .filter(([, v]) => v !== "" && v != null)
        .map(([lineId, qty]) => ({
          lineId: Number(lineId),
          countedQuantity: Number(qty),
          lotNumber: cycleLotMap[lineId] || undefined,
          serialNumber: cycleSerialMap[lineId] || undefined,
        }));
      await inventoryApi.submitCycleCount(activeCountId, { lines });
      toast({ title: "Count submitted" });
      await loadCycleCounts();
      await openCycleCount(activeCountId);
    } catch (e) {
      toast({
        title: "Submit failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function postCycleCount() {
    if (!activeCountId) return;
    try {
      await inventoryApi.postCycleCount(activeCountId);
      toast({ title: "Variances posted to stock" });
      await loadCycleCounts();
      setActiveCountId(null);
      setCycleLines([]);
    } catch (e) {
      toast({
        title: "Post failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function loadKitBom() {
    if (!kitItemId) return;
    try {
      const bom = await inventoryApi.getKitBom(Number(kitItemId));
      setKitBom(Array.isArray(bom) ? bom : []);
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Failed to load BOM",
        variant: "destructive",
      });
    }
  }

  async function saveKitBom() {
    if (!kitItemId || !bomDraft.componentItemCode) return;
    try {
      const components = [
        ...kitBom.map((c) => ({
          componentItemCode: c.componentItemCode,
          quantityPerKit: c.quantityPerKit,
        })),
        {
          componentItemCode: bomDraft.componentItemCode,
          quantityPerKit: Number(bomDraft.quantityPerKit) || 1,
        },
      ];
      const bom = await inventoryApi.replaceKitBom(Number(kitItemId), components);
      setKitBom(Array.isArray(bom) ? bom : []);
      setBomDraft({ componentItemCode: "", quantityPerKit: "1" });
      toast({ title: "BOM updated" });
    } catch (e) {
      toast({
        title: "BOM save failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function assembleKit() {
    if (!kitItemId) return;
    try {
      await inventoryApi.assembleKit(Number(kitItemId), Number(kitAssembleQty) || 1);
      toast({ title: "Kit assembled" });
      await loadItems();
    } catch (e) {
      toast({
        title: "Assemble failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function runLookup() {
    if (!scanCode.trim()) return;
    try {
      const data = await inventoryApi.barcodeLookup(scanCode.trim());
      setLookup(data);
      setWhReceive((f) => ({ ...f, itemCode: data.itemCode || f.itemCode }));
      setWhPutaway((f) => ({ ...f, itemCode: data.itemCode || f.itemCode }));
      setWhPick((f) => ({ ...f, itemCode: data.itemCode || f.itemCode }));
      toast({ title: `Found ${data.itemCode}` });
    } catch (e) {
      setLookup(null);
      toast({
        title: "Not found",
        description: e instanceof Error ? e.message : "Lookup failed",
        variant: "destructive",
      });
    }
  }

  async function submitReceive() {
    try {
      await inventoryApi.warehouseReceive({
        itemCode: whReceive.itemCode,
        quantity: Number(whReceive.quantity),
        locationId: whReceive.locationId ? Number(whReceive.locationId) : undefined,
        lotNumber: whReceive.lotNumber || undefined,
        expiryDate: whReceive.expiryDate || undefined,
        unitCost: whReceive.unitCost ? Number(whReceive.unitCost) : undefined,
        notes: whReceive.notes || undefined,
        supplyLineId: whReceive.supplyLineId ? Number(whReceive.supplyLineId) : undefined,
        quarantine: whReceive.quarantine || undefined,
      });
      toast({ title: "Received to location" });
      setWhReceive({
        itemCode: "",
        quantity: "1",
        locationId: "",
        lotNumber: "",
        expiryDate: "",
        unitCost: "",
        notes: "",
        supplyLineId: "",
        quarantine: false,
      });
      if (scanCode) await runLookup();
      if (tab === "on-order") await loadOnOrder();
    } catch (e) {
      toast({
        title: "Receive failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  function receiveFromSupplyLine(line: any) {
    setTab("warehouse");
    setWhReceive({
      itemCode: line.itemCode || "",
      quantity: String(line.qtyRemaining || 1),
      locationId: line.destinationLocationId ? String(line.destinationLocationId) : "",
      lotNumber: "",
      expiryDate: "",
      unitCost: line.unitCost != null ? String(line.unitCost) : "",
      notes: `PO #${line.poId}`,
      supplyLineId: String(line.id),
      quarantine: false,
    });
    toast({ title: "Supply line loaded", description: "Confirm qty and receive in Warehouse tab." });
  }

  async function generateReplenishment() {
    try {
      setReplenishBusy(true);
      const data = await inventoryApi.generateReplenishment();
      setReplenishment(Array.isArray(data) ? data : []);
      toast({ title: `Generated ${Array.isArray(data) ? data.length : 0} suggestions` });
    } catch (e) {
      toast({
        title: "Generate failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    } finally {
      setReplenishBusy(false);
    }
  }

  async function loadReplenishment() {
    try {
      const data = await inventoryApi.listReplenishment("OPEN");
      setReplenishment(Array.isArray(data) ? data : []);
    } catch {
      setReplenishment([]);
    }
  }

  async function submitPutaway() {
    try {
      const serials = whPutaway.serialNumbers
        .split(/[\s,]+/)
        .map((s) => s.trim())
        .filter(Boolean);
      await inventoryApi.warehousePutaway({
        itemCode: whPutaway.itemCode,
        quantity: Number(whPutaway.quantity),
        fromLocationId: Number(whPutaway.fromLocationId),
        toLocationId: Number(whPutaway.toLocationId),
        lotNumber: whPutaway.lotNumber || undefined,
        serialNumbers: serials.length ? serials : undefined,
        notes: whPutaway.notes || undefined,
      });
      toast({ title: "Putaway completed" });
      setWhPutaway({
        itemCode: "",
        quantity: "1",
        fromLocationId: "",
        toLocationId: "",
        lotNumber: "",
        serialNumbers: "",
        notes: "",
      });
      if (scanCode) await runLookup();
    } catch (e) {
      toast({
        title: "Putaway failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function submitPick() {
    try {
      await inventoryApi.warehousePick({
        itemCode: whPick.itemCode,
        quantity: Number(whPick.quantity),
        locationId: Number(whPick.locationId),
        notes: whPick.notes || undefined,
      });
      toast({ title: "Pick completed" });
      if (scanCode) await runLookup();
    } catch (e) {
      toast({
        title: "Pick failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function loadLocationStock() {
    if (!stockLocationId) return;
    try {
      const data = await inventoryApi.locationPositions(Number(stockLocationId));
      setLocationStock(Array.isArray(data) ? data : []);
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Failed to load stock",
        variant: "destructive",
      });
    }
  }

  async function createLocation() {
    try {
      const payload = {
        code: locForm.code,
        name: locForm.name,
        type: locForm.type,
        address: locForm.address || undefined,
        aisle: locForm.aisle || undefined,
        bay: locForm.bay || undefined,
        pickSequence: locForm.pickSequence ? Number(locForm.pickSequence) : undefined,
        active: true,
      };
      if (editingLocId != null) {
        await inventoryApi.updateLocation(editingLocId, payload);
        toast({ title: "Location updated" });
      } else {
        await inventoryApi.createLocation(payload);
        toast({ title: "Location created" });
      }
      setLocForm({
        code: "",
        name: "",
        type: "WAREHOUSE",
        address: "",
        aisle: "",
        bay: "",
        pickSequence: "",
      });
      setEditingLocId(null);
      await loadLocations();
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Save failed",
        variant: "destructive",
      });
    }
  }

  async function startEditLocation(loc: any) {
    setEditingLocId(loc.id);
    setLocForm({
      code: loc.code || "",
      name: loc.name || "",
      type: loc.type || "WAREHOUSE",
      address: loc.address || "",
      aisle: loc.aisle || "",
      bay: loc.bay || "",
      pickSequence: loc.pickSequence != null ? String(loc.pickSequence) : "",
    });
  }

  async function deactivateLocation(id: number) {
    try {
      await inventoryApi.deactivateLocation(id);
      toast({ title: "Location deactivated" });
      if (editingLocId === id) {
        setEditingLocId(null);
        setLocForm({
          code: "",
          name: "",
          type: "WAREHOUSE",
          address: "",
          aisle: "",
          bay: "",
          pickSequence: "",
        });
      }
      await loadLocations();
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Deactivate failed",
        variant: "destructive",
      });
    }
  }

  async function createReservation() {
    if (!resForm.itemCode || !resForm.quantity) return;
    try {
      await inventoryApi.createReservation({
        itemCode: resForm.itemCode,
        quantity: Number(resForm.quantity),
        locationId: resForm.locationId ? Number(resForm.locationId) : undefined,
      });
      toast({ title: "Stock reserved" });
      setResForm({ itemCode: "", quantity: "1", locationId: "" });
      await loadReservations();
    } catch (e) {
      toast({
        title: "Reserve failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function releaseReservation(id: number) {
    try {
      await inventoryApi.releaseReservation(id);
      toast({ title: "Reservation released" });
      await loadReservations();
    } catch (e) {
      toast({
        title: "Release failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function submitReturn() {
    if (!returnForm.itemCode || !returnForm.quantity) return;
    try {
      await inventoryApi.createReturn({
        referenceType: returnForm.referenceType,
        referenceId: returnForm.referenceId ? Number(returnForm.referenceId) : undefined,
        reasonCode: returnForm.reasonCode || undefined,
        lines: [{ itemCode: returnForm.itemCode, quantity: Number(returnForm.quantity) }],
      });
      toast({ title: "Return created" });
      setReturnForm({ itemCode: "", quantity: "1", reasonCode: "", referenceType: "MANUAL", referenceId: "" });
      await loadReturns();
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Create return failed",
        variant: "destructive",
      });
    }
  }

  async function receiveReturnAction(id: number) {
    try {
      await inventoryApi.receiveReturn(id);
      toast({ title: "Return received into stock" });
      await loadReturns();
    } catch (e) {
      toast({
        title: "Receive failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function cancelReturnAction(id: number) {
    try {
      await inventoryApi.cancelReturn(id);
      toast({ title: "Return cancelled" });
      await loadReturns();
    } catch (e) {
      toast({
        title: "Cancel failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function loadReport(type: "aging" | "abc" | "dead-stock" | "reorder") {
    setReportType(type);
    setReportLoading(true);
    try {
      let data;
      if (type === "aging") data = await inventoryApi.agingReport();
      else if (type === "abc") data = await inventoryApi.abcReport();
      else if (type === "dead-stock") data = await inventoryApi.deadStockReport();
      else data = await inventoryApi.reorderReport();
      setReportData(data);
    } catch (e) {
      toast({
        title: "Report failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    } finally {
      setReportLoading(false);
    }
  }

  async function createAttributeDef() {
    if (!attrForm.attrKey.trim()) return;
    try {
      const options =
        attrForm.dataType === "SELECT"
          ? attrForm.options
              .split(",")
              .map((o) => o.trim())
              .filter(Boolean)
          : undefined;
      await inventoryApi.createAttribute({
        entityType: "ITEM",
        attrKey: attrForm.attrKey.trim(),
        label: attrForm.label.trim() || undefined,
        dataType: attrForm.dataType,
        required: attrForm.required,
        options,
      });
      toast({ title: "Attribute created" });
      setAttrForm({ attrKey: "", label: "", dataType: "STRING", required: false, options: "" });
      await loadAttributeDefs();
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Create failed",
        variant: "destructive",
      });
    }
  }

  async function deleteAttributeDefAction(id: number) {
    try {
      await inventoryApi.deleteAttribute(id);
      toast({ title: "Attribute deleted" });
      await loadAttributeDefs();
    } catch (e) {
      toast({
        title: "Delete failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function createUomAction() {
    if (!uomForm.itemId || !uomForm.fromUom || !uomForm.toUom || !uomForm.factor) return;
    try {
      await inventoryApi.createUomConversion({
        itemId: Number(uomForm.itemId),
        fromUom: uomForm.fromUom.trim(),
        toUom: uomForm.toUom.trim(),
        factor: Number(uomForm.factor),
      });
      toast({ title: "UOM conversion created" });
      setUomForm({ itemId: "", fromUom: "CASE", toUom: "EA", factor: "12" });
      await loadUomAndReasons();
    } catch (e) {
      toast({
        title: "UOM create failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function createReasonAction() {
    if (!reasonForm.code.trim()) return;
    try {
      await inventoryApi.createReasonCode({
        code: reasonForm.code.trim(),
        label: reasonForm.label.trim() || undefined,
        movementTypes: reasonForm.movementTypes.trim() || undefined,
      });
      toast({ title: "Reason code created" });
      setReasonForm({ code: "", label: "", movementTypes: "ADJUST,ISSUE,RETURN" });
      await loadUomAndReasons();
    } catch (e) {
      toast({
        title: "Reason create failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function approveReplenishmentOnly(s: any) {
    try {
      await inventoryApi.approveReplenishment(s.id);
      toast({ title: "Approved" });
      await loadReplenishment();
    } catch (e) {
      toast({
        title: "Approve failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function approveReplenishmentCreatePr(s: any) {
    try {
      const item = items.find((i) => i.itemCode === s.itemCode || i.id === s.itemId);
      const qty = Number(s.suggestedQty) || 1;
      const unitPrice = item?.unitCost != null ? Number(item.unitCost) : 10;
      const created = (await requisitionApi.create({
        department: "Inventory",
        justification:
          `Replenishment: ${s.itemCode} — avail ${s.available}, on-order ${s.onOrder}, ` +
          `projected ${s.projectedAvailable}, reason ${s.reason}`,
        estimatedBudget: qty * unitPrice,
        items: [
          {
            itemName: s.itemName || item?.name || s.itemCode,
            itemCode: s.itemCode,
            description: `Replenishment suggestion #${s.id}`,
            quantity: qty,
            unit: item?.unit || "EA",
            estimatedUnitPrice: unitPrice,
            category: item?.category,
          },
        ],
      })) as { id?: number; requisitionId?: number };
      const reqId = Number(created?.requisitionId ?? created?.id);
      if (!reqId) {
        throw new Error("Requisition created but no id returned");
      }
      try {
        await requisitionApi.submit(reqId);
      } catch {
        // DRAFT may already be submitted by policy; continue linking
      }
      await inventoryApi.approveReplenishment(s.id, { requisitionId: reqId });
      toast({
        title: "PR created, submitted & linked",
        description: `Requisition #${reqId} · suggestion marked ORDERED`,
      });
      await loadReplenishment();
    } catch (e) {
      toast({
        title: "Approve & create PR failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function loadItemAttributeValues(itemId: string) {
    setAttrItemId(itemId);
    if (!itemId) {
      setItemAttrValues({});
      return;
    }
    try {
      const data = await inventoryApi.getItemAttributes(itemId);
      const map: Record<string, string> = {};
      Object.entries(data || {}).forEach(([k, v]) => {
        map[k] = v != null ? String(v) : "";
      });
      setItemAttrValues(map);
    } catch (e) {
      setItemAttrValues({});
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Failed to load attributes",
        variant: "destructive",
      });
    }
  }

  async function saveItemAttributeValues() {
    if (!attrItemId) return;
    try {
      await inventoryApi.setItemAttributes(attrItemId, itemAttrValues);
      toast({ title: "Item attributes saved" });
    } catch (e) {
      toast({
        title: "Save failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function createWaveAction() {
    const lines =
      waveDraftLines.length > 0
        ? waveDraftLines
        : waveForm.itemCode
          ? [
              {
                itemCode: waveForm.itemCode,
                quantity: Number(waveForm.quantity),
                locationId: waveForm.locationId ? Number(waveForm.locationId) : undefined,
              },
            ]
          : [];
    if (lines.length === 0) return;
    try {
      await inventoryApi.createWave({
        fromLocationId: waveForm.fromLocationId ? Number(waveForm.fromLocationId) : undefined,
        lines,
      });
      toast({ title: `Wave created (${lines.length} line${lines.length === 1 ? "" : "s"})` });
      setWaveForm({ itemCode: "", quantity: "1", locationId: "", fromLocationId: "" });
      setWaveDraftLines([]);
      await loadWaves();
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Create wave failed",
        variant: "destructive",
      });
    }
  }

  function addWaveDraftLine() {
    if (!waveForm.itemCode || !waveForm.quantity) return;
    setWaveDraftLines([
      ...waveDraftLines,
      {
        itemCode: waveForm.itemCode,
        quantity: Number(waveForm.quantity),
        locationId: waveForm.locationId ? Number(waveForm.locationId) : undefined,
      },
    ]);
    setWaveForm({ ...waveForm, itemCode: "", quantity: "1", locationId: "" });
  }

  async function openWaveLines(id: number) {
    try {
      setActiveWaveId(id);
      const lines = await inventoryApi.waveLines(id);
      setWaveLines(Array.isArray(lines) ? lines : []);
    } catch (e) {
      toast({
        title: "Load lines failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function executeWaveAction(id: number) {
    try {
      await inventoryApi.executeWave(id);
      toast({ title: "Wave executed" });
      await loadWaves();
      if (activeWaveId === id) await openWaveLines(id);
    } catch (e) {
      toast({
        title: "Execute failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function cancelWaveAction(id: number) {
    try {
      await inventoryApi.cancelWave(id);
      toast({ title: "Wave cancelled" });
      await loadWaves();
      if (activeWaveId === id) {
        setActiveWaveId(null);
        setWaveLines([]);
      }
    } catch (e) {
      toast({
        title: "Cancel failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function packFromWaveAction(id: number) {
    try {
      const pack = (await inventoryApi.packFromWave(id)) as { id?: number };
      toast({ title: "Pack order created from wave" });
      await Promise.all([loadWaves(), loadPacks()]);
      if (pack?.id) await openPackLines(Number(pack.id));
    } catch (e) {
      toast({
        title: "Pack failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function openPackLines(id: number) {
    try {
      setActivePackId(id);
      const lines = await inventoryApi.packLines(id);
      setPackLines(Array.isArray(lines) ? lines : []);
    } catch (e) {
      toast({
        title: "Load pack lines failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function confirmPackLineAction(lineId: number) {
    if (!activePackId) return;
    try {
      await inventoryApi.confirmPackLine(activePackId, { lineId });
      toast({ title: "Line confirmed" });
      await Promise.all([openPackLines(activePackId), loadPacks()]);
    } catch (e) {
      toast({
        title: "Confirm failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function scanConfirmPack() {
    if (!activePackId || !packScan.trim()) return;
    try {
      await inventoryApi.confirmPackLine(activePackId, { barcode: packScan.trim() });
      toast({ title: "Scanned line confirmed" });
      setPackScan("");
      await Promise.all([openPackLines(activePackId), loadPacks()]);
    } catch (e) {
      toast({
        title: "Scan confirm failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function markPackedAction(id: number) {
    try {
      await inventoryApi.markPacked(id);
      toast({ title: "Pack marked as packed" });
      await loadPacks();
      if (activePackId === id) await openPackLines(id);
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function shipPackAction(id: number) {
    try {
      const carrierCode = window.prompt("Carrier code (optional)", "") || undefined;
      const trackingNumber = window.prompt("Tracking # (optional)", "") || undefined;
      await inventoryApi.shipPack(id, { carrierCode, trackingNumber });
      toast({ title: "Pack shipped" });
      await loadPacks();
    } catch (e) {
      toast({
        title: "Ship failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function runPutawaySuggestion() {
    if (!putawayCode.trim()) return;
    try {
      const data = await inventoryApi.putawaySuggestion(putawayCode.trim());
      setPutawaySuggestion(data);
    } catch (e) {
      setPutawaySuggestion(null);
      toast({
        title: "Not found",
        description: e instanceof Error ? e.message : "Lookup failed",
        variant: "destructive",
      });
    }
  }

  function applyPutawaySuggestion(locationId?: number) {
    if (!putawaySuggestion) return;
    const toId = locationId ?? putawaySuggestion.suggestedLocationId;
    if (!toId) {
      toast({ title: "No suggested location", variant: "destructive" });
      return;
    }
    const staging = locations.find(
      (l) => l.active && String(l.type || "").toUpperCase() === "STAGING"
    ) || locations.find((l) => l.active && /staging/i.test(l.code || ""));
    setWhPutaway({
      ...whPutaway,
      itemCode: putawaySuggestion.itemCode || putawayCode.trim(),
      toLocationId: String(toId),
      fromLocationId: staging ? String(staging.id) : whPutaway.fromLocationId,
    });
    setTab("warehouse");
    toast({
      title: "Putaway form filled",
      description: `To ${putawaySuggestion.suggestedLocationCode || toId} — confirm qty and submit on Warehouse tab.`,
    });
  }

  async function retryOutboxEvent(id: number) {
    try {
      await inventoryApi.retryOutbox(id);
      toast({ title: "Outbox event queued for retry" });
      await loadOutbox();
    } catch (e) {
      toast({
        title: "Retry failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function createHandlingUnit() {
    try {
      await inventoryApi.createHandlingUnit({
        huCode: huForm.huCode.trim(),
        type: huForm.type,
        locationId: huForm.locationId ? Number(huForm.locationId) : undefined,
        packOrderId: huForm.packOrderId ? Number(huForm.packOrderId) : undefined,
        carrierCode: huForm.carrierCode.trim() || undefined,
        trackingNumber: huForm.trackingNumber.trim() || undefined,
      });
      toast({ title: "Handling unit created" });
      setHuForm({
        huCode: "",
        type: "CARTON",
        locationId: "",
        packOrderId: "",
        carrierCode: "",
        trackingNumber: "",
      });
      await loadHandlingUnits();
    } catch (e) {
      toast({
        title: "Create HU failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function attachHuAction(huId: number, packId: number) {
    try {
      await inventoryApi.attachHuToPack(huId, packId);
      toast({ title: "HU attached to pack" });
      await loadHandlingUnits();
    } catch (e) {
      toast({
        title: "Attach failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function runRfScan() {
    try {
      const payload: Record<string, unknown> = {};
      if (rfForm.locationCode.trim()) payload.locationCode = rfForm.locationCode.trim();
      if (rfForm.itemCode.trim()) payload.itemCode = rfForm.itemCode.trim();
      if (rfForm.barcode.trim()) payload.barcode = rfForm.barcode.trim();
      if (rfForm.quantity.trim()) payload.quantity = Number(rfForm.quantity);
      if (rfForm.packId.trim()) payload.packId = Number(rfForm.packId);
      if (rfForm.taskId.trim()) payload.taskId = Number(rfForm.taskId);
      const data: any = await inventoryApi.rfScan(payload);
      setRfResult(data);
      toast({ title: data?.step || "Scan processed", description: data?.message });
      if (payload.packId) await loadPacks();
    } catch (e) {
      setRfResult(null);
      toast({
        title: "RF scan failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function submitTransfer() {
    try {
      await inventoryApi.createTransfer({
        fromLocationId: Number(xfer.fromLocationId),
        toLocationId: Number(xfer.toLocationId),
        notes: xfer.notes || undefined,
        completeImmediately: false,
        lines: [{ itemCode: xfer.itemCode, quantity: Number(xfer.quantity) }],
      });
      toast({ title: "Transfer draft created — ship when ready" });
      setXfer({ fromLocationId: "", toLocationId: "", itemCode: "", quantity: "1", notes: "" });
      await loadTransfers();
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Transfer failed",
        variant: "destructive",
      });
    }
  }

  async function shipTransfer(id: number) {
    try {
      await inventoryApi.shipTransfer(id);
      toast({ title: "Transfer shipped (in transit)" });
      await loadTransfers();
    } catch (e) {
      toast({
        title: "Ship failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function receiveTransfer(id: number) {
    try {
      await inventoryApi.receiveTransfer(id);
      toast({ title: "Transfer received" });
      await loadTransfers();
    } catch (e) {
      toast({
        title: "Receive failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function cancelTransfer(id: number) {
    try {
      await inventoryApi.cancelTransfer(id);
      toast({ title: "Transfer cancelled" });
      await loadTransfers();
    } catch (e) {
      toast({
        title: "Cancel failed",
        description: e instanceof Error ? e.message : "Error",
        variant: "destructive",
      });
    }
  }

  async function saveConfig() {
    try {
      const updated = await inventoryApi.updateConfig({
        profileCode: config.profileCode,
        allowNegativeStock: config.allowNegativeStock,
        autoReserveOnPoApproval: config.autoReserveOnPoApproval,
        trackPurchaseSupplyOnPoApproval: config.trackPurchaseSupplyOnPoApproval,
        autoReceiveOnDelivery: config.autoReceiveOnDelivery,
        lowStockStrategy: config.lowStockStrategy,
        valuationMethod: config.valuationMethod,
        defaultLocationId: config.defaultLocationId
          ? Number(config.defaultLocationId)
          : undefined,
        enabledModules: config.enabledModules || [],
        uiPreferences: config.uiPreferences,
      });
      setConfig(updated);
      toast({ title: "Inventory config saved" });
    } catch (e) {
      toast({
        title: "Error",
        description: e instanceof Error ? e.message : "Save failed",
        variant: "destructive",
      });
    }
  }

  function toggleModule(key: string, on: boolean) {
    const current: string[] = Array.isArray(config?.enabledModules)
      ? [...config.enabledModules]
      : [];
    const next = on
      ? Array.from(new Set([...current, key]))
      : current.filter((m) => m !== key);
    setConfig({ ...config, enabledModules: next });
  }

  return (
    <RequireAccess permission="inventory:update">
      <DashboardLayout>
        <div className="space-y-4 p-4 md:p-6">
          <div className="flex items-center justify-between gap-3">
            <div>
              <h1 className="text-xl font-semibold tracking-tight">Inventory operations</h1>
              <p className="text-sm text-muted-foreground">
                Locations, warehouse receive/putaway/pick, transfers, and valuation
              </p>
            </div>
            <Button asChild variant="outline" size="sm">
              <Link href="/inventory">
                <ArrowLeft className="mr-1.5 h-3.5 w-3.5" />
                Back to catalog
              </Link>
            </Button>
          </div>

          <Tabs value={tab} onValueChange={setTab}>
            <TabsList className="flex h-auto flex-wrap gap-1">
              <TabsTrigger value="locations" className="gap-1.5">
                <MapPin className="h-3.5 w-3.5" /> Locations
              </TabsTrigger>
              <TabsTrigger value="movements" className="gap-1.5">
                <ScrollText className="h-3.5 w-3.5" /> Movements
              </TabsTrigger>
              {moduleOn(config, "TRANSFERS") && (
                <TabsTrigger value="transfers" className="gap-1.5">
                  <ArrowLeftRight className="h-3.5 w-3.5" /> Transfers
                </TabsTrigger>
              )}
              {moduleOn(config, "WAREHOUSE") && (
                <TabsTrigger value="warehouse" className="gap-1.5">
                  <Package className="h-3.5 w-3.5" /> Warehouse
                </TabsTrigger>
              )}
              {moduleOn(config, "WAREHOUSE") && (
                <TabsTrigger value="waves" className="gap-1.5">
                  <Waves className="h-3.5 w-3.5" /> Waves &amp; packs
                </TabsTrigger>
              )}
              {moduleOn(config, "CYCLE_COUNTS") && (
                <TabsTrigger value="counts" className="gap-1.5">
                  <ClipboardCheck className="h-3.5 w-3.5" /> Counts
                </TabsTrigger>
              )}
              {moduleOn(config, "LOT_TRACKING") && (
                <TabsTrigger value="lots" className="gap-1.5">
                  <Layers className="h-3.5 w-3.5" /> Lots
                </TabsTrigger>
              )}
              {moduleOn(config, "KITS") && (
                <TabsTrigger value="kits" className="gap-1.5">
                  <Boxes className="h-3.5 w-3.5" /> Kits
                </TabsTrigger>
              )}
              {moduleOn(config, "RESERVATIONS") && (
                <TabsTrigger value="reservations" className="gap-1.5">
                  <Lock className="h-3.5 w-3.5" /> Reservations
                </TabsTrigger>
              )}
              <TabsTrigger value="on-order" className="gap-1.5">
                <Truck className="h-3.5 w-3.5" /> On order
              </TabsTrigger>
              {moduleOn(config, "ATTRIBUTES") && (
                <TabsTrigger value="attributes" className="gap-1.5">
                  <Tag className="h-3.5 w-3.5" /> Attributes
                </TabsTrigger>
              )}
              {moduleOn(config, "RETURNS") && (
                <TabsTrigger value="returns" className="gap-1.5">
                  <Undo2 className="h-3.5 w-3.5" /> Returns / RMA
                </TabsTrigger>
              )}
              <TabsTrigger value="config" className="gap-1.5">
                <Settings2 className="h-3.5 w-3.5" /> Config
              </TabsTrigger>
              <TabsTrigger value="valuation" className="gap-1.5">
                <DollarSign className="h-3.5 w-3.5" /> Valuation
              </TabsTrigger>
              {moduleOn(config, "REPORTS") && (
                <TabsTrigger value="reports" className="gap-1.5">
                  <BarChart3 className="h-3.5 w-3.5" /> Reports
                </TabsTrigger>
              )}
              <TabsTrigger value="approvals" className="gap-1.5">
                <ClipboardCheck className="h-3.5 w-3.5" /> Approvals
              </TabsTrigger>
              <TabsTrigger value="outbox" className="gap-1.5">
                <Inbox className="h-3.5 w-3.5" /> Outbox
              </TabsTrigger>
              {moduleOn(config, "WAREHOUSE") && (
                <TabsTrigger value="rf-hu" className="gap-1.5">
                  <ScanLine className="h-3.5 w-3.5" /> RF / HU
                </TabsTrigger>
              )}
            </TabsList>

            {loading && (
              <div className="flex items-center gap-2 py-8 text-sm text-muted-foreground">
                <Loader2 className="h-4 w-4 animate-spin" /> Loading…
              </div>
            )}

            <TabsContent value="locations" className="space-y-4">
              <div className="grid gap-3 rounded-lg border p-4 md:grid-cols-5">
                <div>
                  <Label className="text-xs">Code</Label>
                  <Input
                    className="h-8 text-xs"
                    value={locForm.code}
                    disabled={editingLocId != null}
                    onChange={(e) => setLocForm({ ...locForm, code: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Name</Label>
                  <Input
                    className="h-8 text-xs"
                    value={locForm.name}
                    onChange={(e) => setLocForm({ ...locForm, name: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Type</Label>
                  <Select
                    value={locForm.type}
                    onValueChange={(v) => setLocForm({ ...locForm, type: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {["WAREHOUSE", "ZONE", "BIN", "STORE", "VIRTUAL"].map((t) => (
                        <SelectItem key={t} value={t}>
                          {t}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">Address</Label>
                  <Input
                    className="h-8 text-xs"
                    value={locForm.address}
                    onChange={(e) => setLocForm({ ...locForm, address: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Aisle</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={locForm.aisle}
                    onChange={(e) => setLocForm({ ...locForm, aisle: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Bay</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={locForm.bay}
                    onChange={(e) => setLocForm({ ...locForm, bay: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Pick seq</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    value={locForm.pickSequence}
                    onChange={(e) => setLocForm({ ...locForm, pickSequence: e.target.value })}
                  />
                </div>
                <div className="flex items-end gap-2">
                  <Button size="sm" className="h-8 flex-1 text-xs" onClick={createLocation}>
                    {editingLocId != null ? (
                      <>Save</>
                    ) : (
                      <>
                        <Plus className="mr-1 h-3.5 w-3.5" /> Add
                      </>
                    )}
                  </Button>
                  {editingLocId != null && (
                    <Button
                      size="sm"
                      variant="outline"
                      className="h-8 text-xs"
                      onClick={() => {
                        setEditingLocId(null);
                        setLocForm({
                          code: "",
                          name: "",
                          type: "WAREHOUSE",
                          address: "",
                          aisle: "",
                          bay: "",
                          pickSequence: "",
                        });
                      }}
                    >
                      Cancel
                    </Button>
                  )}
                </div>
              </div>
              <div className="flex justify-end">
                <ColumnCustomizer
                  defs={locCols.defs}
                  prefs={locCols.prefs}
                  onToggle={locCols.setVisible}
                  onReorder={locCols.reorder}
                  onReset={locCols.reset}
                />
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    {locCols.columns.map((c) => (
                      <TableHead key={c.id}>{c.label}</TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {locations.map((l) => (
                    <TableRow key={l.id} className={!l.active ? "opacity-50" : undefined}>
                      {locCols.columns.map((c) => {
                        if (c.id === "code")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              {l.code}
                            </TableCell>
                          );
                        if (c.id === "name")
                          return <TableCell key={c.id}>{l.name}</TableCell>;
                        if (c.id === "type")
                          return <TableCell key={c.id}>{l.type}</TableCell>;
                        if (c.id === "active")
                          return (
                            <TableCell key={c.id}>{l.active ? "Yes" : "No"}</TableCell>
                          );
                        if (c.id === "actions")
                          return (
                            <TableCell key={c.id} className="space-x-1">
                              <Button
                                size="sm"
                                variant="ghost"
                                className="h-7 px-2 text-xs"
                                onClick={() => startEditLocation(l)}
                              >
                                <Pencil className="h-3 w-3" />
                              </Button>
                              {l.active && (
                                <Button
                                  size="sm"
                                  variant="ghost"
                                  className="h-7 px-2 text-xs text-red-600"
                                  onClick={() => deactivateLocation(l.id)}
                                >
                                  <Ban className="h-3 w-3" />
                                </Button>
                              )}
                            </TableCell>
                          );
                        return null;
                      })}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="movements" className="space-y-4">
              <div className="flex flex-wrap gap-2">
                <Input
                  className="h-8 max-w-xs text-xs"
                  placeholder="Filter by item code"
                  value={movementFilter}
                  onChange={(e) => setMovementFilter(e.target.value)}
                />
                <Button size="sm" className="h-8 text-xs" onClick={loadMovements}>
                  Refresh
                </Button>
                <ColumnCustomizer
                  defs={movCols.defs}
                  prefs={movCols.prefs}
                  onToggle={movCols.setVisible}
                  onReorder={movCols.reorder}
                  onReset={movCols.reset}
                />
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    {movCols.columns.map((c) => (
                      <TableHead key={c.id}>{c.label}</TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {movements.map((m) => (
                    <TableRow key={m.id}>
                      {movCols.columns.map((c) => {
                        if (c.id === "when")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {m.createdAt ? new Date(m.createdAt).toLocaleString() : "—"}
                            </TableCell>
                          );
                        if (c.id === "type")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              {m.movementType}
                            </TableCell>
                          );
                        if (c.id === "sku")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              {m.itemCode}
                            </TableCell>
                          );
                        if (c.id === "delta")
                          return <TableCell key={c.id}>{m.quantityDelta}</TableCell>;
                        if (c.id === "onHand")
                          return (
                            <TableCell key={c.id}>
                              {m.quantityBefore} → {m.quantityAfter}
                            </TableCell>
                          );
                        if (c.id === "location")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {m.locationId ?? "—"}
                            </TableCell>
                          );
                        if (c.id === "unitCost")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {m.unitCost != null ? Number(m.unitCost).toFixed(2) : "—"}
                            </TableCell>
                          );
                        if (c.id === "notes")
                          return (
                            <TableCell key={c.id} className="max-w-[200px] truncate text-xs">
                              {m.notes || "—"}
                            </TableCell>
                          );
                        return null;
                      })}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="transfers" className="space-y-4">
              <div className="grid gap-3 rounded-lg border p-4 md:grid-cols-5">
                <div>
                  <Label className="text-xs">From</Label>
                  <Select
                    value={xfer.fromLocationId}
                    onValueChange={(v) => setXfer({ ...xfer, fromLocationId: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Location" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code} — {l.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">To</Label>
                  <Select
                    value={xfer.toLocationId}
                    onValueChange={(v) => setXfer({ ...xfer, toLocationId: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Location" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code} — {l.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={xfer.itemCode}
                    onValueChange={(v) => setXfer({ ...xfer, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode} — {i.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">Qty</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    min={1}
                    value={xfer.quantity}
                    onChange={(e) => setXfer({ ...xfer, quantity: e.target.value })}
                  />
                </div>
                <div className="flex items-end">
                  <Button size="sm" className="h-8 w-full text-xs" onClick={submitTransfer}>
                    Create draft
                  </Button>
                </div>
              </div>
              <div className="flex justify-end">
                <ColumnCustomizer
                  defs={xferCols.defs}
                  prefs={xferCols.prefs}
                  onToggle={xferCols.setVisible}
                  onReorder={xferCols.reorder}
                  onReset={xferCols.reset}
                />
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    {xferCols.columns.map((c) => (
                      <TableHead key={c.id}>{c.label}</TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {transfers.map((t) => (
                    <TableRow key={t.id}>
                      {xferCols.columns.map((c) => {
                        if (c.id === "number")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              {t.transferNumber}
                            </TableCell>
                          );
                        if (c.id === "route")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {t.fromLocationId} → {t.toLocationId}
                            </TableCell>
                          );
                        if (c.id === "status")
                          return <TableCell key={c.id}>{t.status}</TableCell>;
                        if (c.id === "completed")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {t.completedAt
                                ? new Date(t.completedAt).toLocaleString()
                                : t.shippedAt
                                  ? `Shipped ${new Date(t.shippedAt).toLocaleString()}`
                                  : "—"}
                            </TableCell>
                          );
                        if (c.id === "actions")
                          return (
                            <TableCell key={c.id} className="space-x-1 text-right">
                              {t.status === "DRAFT" && (
                                <>
                                  <Button
                                    size="sm"
                                    className="h-7 text-[11px]"
                                    onClick={() => shipTransfer(t.id)}
                                  >
                                    Ship
                                  </Button>
                                  <Button
                                    size="sm"
                                    variant="outline"
                                    className="h-7 text-[11px]"
                                    onClick={() => cancelTransfer(t.id)}
                                  >
                                    Cancel
                                  </Button>
                                </>
                              )}
                              {t.status === "IN_TRANSIT" && (
                                <Button
                                  size="sm"
                                  className="h-7 text-[11px]"
                                  onClick={() => receiveTransfer(t.id)}
                                >
                                  Receive
                                </Button>
                              )}
                              {t.status !== "DRAFT" && t.status !== "IN_TRANSIT" && (
                                <span className="text-[10px] text-muted-foreground">—</span>
                              )}
                            </TableCell>
                          );
                        return null;
                      })}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="warehouse" className="space-y-4">
              <div className="rounded-lg border p-4 space-y-3">
                <div className="flex flex-wrap items-end gap-2">
                  <div className="min-w-[200px] flex-1">
                    <Label className="text-xs">Scan SKU / barcode</Label>
                    <Input
                      className="h-8 font-mono text-xs"
                      placeholder="e.g. IT-001"
                      value={scanCode}
                      onChange={(e) => setScanCode(e.target.value)}
                      onKeyDown={(e) => e.key === "Enter" && runLookup()}
                    />
                  </div>
                  <Button size="sm" className="h-8 text-xs" onClick={runLookup}>
                    <Search className="mr-1 h-3.5 w-3.5" /> Lookup
                  </Button>
                </div>
                {lookup && (
                  <div className="rounded-md bg-muted/50 p-3 text-sm">
                    <div className="font-medium">
                      {lookup.itemCode} — {lookup.name}
                    </div>
                    <div className="text-xs text-muted-foreground">
                      {lookup.barcode ? `Barcode ${lookup.barcode} · ` : ""}
                      On hand {lookup.quantityOnHand} · Available {lookup.available}
                      {lookup.trackingMode && lookup.trackingMode !== "NONE"
                        ? ` · ${lookup.trackingMode}`
                        : ""}
                    </div>
                    {(lookup.positions || []).length > 0 && (
                      <div className="mt-2 flex flex-wrap gap-2">
                        {lookup.positions.map((p: any) => (
                          <span
                            key={p.id}
                            className="rounded border bg-background px-2 py-0.5 font-mono text-[11px]"
                          >
                            {p.locationCode}: {p.onHand}
                            {p.reserved ? ` (r${p.reserved})` : ""}
                          </span>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </div>

              <div className="grid gap-4 lg:grid-cols-3">
                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Receive (dock / staging)</h3>
                  <Label className="text-xs">Against on-order (optional)</Label>
                  <Select
                    value={whReceive.supplyLineId || "__none__"}
                    onValueChange={(v) => {
                      if (v === "__none__") {
                        setWhReceive({ ...whReceive, supplyLineId: "" });
                        return;
                      }
                      const line = onOrderLines.find((l) => String(l.id) === v);
                      if (line) {
                        setWhReceive({
                          ...whReceive,
                          supplyLineId: String(line.id),
                          itemCode: line.itemCode || whReceive.itemCode,
                          quantity: String(line.qtyRemaining || whReceive.quantity),
                          unitCost:
                            line.unitCost != null ? String(line.unitCost) : whReceive.unitCost,
                          locationId: line.destinationLocationId
                            ? String(line.destinationLocationId)
                            : whReceive.locationId,
                          notes: `PO #${line.poId}`,
                        });
                      }
                    }}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Open supply line…" />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="__none__">Manual (no PO supply)</SelectItem>
                      {onOrderLines.map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          PO #{l.poId} · {l.itemCode} · rem {l.qtyRemaining}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={whReceive.itemCode}
                    onValueChange={(v) => setWhReceive({ ...whReceive, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Qty</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    min={1}
                    value={whReceive.quantity}
                    onChange={(e) => setWhReceive({ ...whReceive, quantity: e.target.value })}
                  />
                  <Label className="text-xs">Location (blank = STAGING)</Label>
                  <Select
                    value={whReceive.locationId || "__staging__"}
                    onValueChange={(v) =>
                      setWhReceive({
                        ...whReceive,
                        locationId: v === "__staging__" ? "" : v,
                      })
                    }
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="__staging__">STAGING (default)</SelectItem>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Lot # (lot-tracked items)</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={whReceive.lotNumber}
                    onChange={(e) => setWhReceive({ ...whReceive, lotNumber: e.target.value })}
                  />
                  <Label className="text-xs">Expiry (optional)</Label>
                  <Input
                    className="h-8 text-xs"
                    type="date"
                    value={whReceive.expiryDate}
                    onChange={(e) => setWhReceive({ ...whReceive, expiryDate: e.target.value })}
                  />
                  <Label className="text-xs">Unit cost (optional)</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    step="0.01"
                    value={whReceive.unitCost}
                    onChange={(e) => setWhReceive({ ...whReceive, unitCost: e.target.value })}
                  />
                  <label className="flex items-center gap-2 text-xs">
                    <input
                      type="checkbox"
                      checked={whReceive.quarantine}
                      onChange={(e) =>
                        setWhReceive({ ...whReceive, quarantine: e.target.checked })
                      }
                    />
                    Receive into quarantine (QA hold)
                  </label>
                  <Button size="sm" className="h-8 w-full text-xs" onClick={submitReceive}>
                    Receive
                  </Button>
                </div>

                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Putaway</h3>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={whPutaway.itemCode}
                    onValueChange={(v) => setWhPutaway({ ...whPutaway, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Qty</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    min={1}
                    value={whPutaway.quantity}
                    onChange={(e) => setWhPutaway({ ...whPutaway, quantity: e.target.value })}
                  />
                  <Label className="text-xs">From</Label>
                  <Select
                    value={whPutaway.fromLocationId}
                    onValueChange={(v) => setWhPutaway({ ...whPutaway, fromLocationId: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="From" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">To</Label>
                  <Select
                    value={whPutaway.toLocationId}
                    onValueChange={(v) => setWhPutaway({ ...whPutaway, toLocationId: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="To" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Lot # (required for lot items)</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={whPutaway.lotNumber}
                    onChange={(e) => setWhPutaway({ ...whPutaway, lotNumber: e.target.value })}
                  />
                  <Label className="text-xs">Serials (comma-separated)</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    placeholder="SN1, SN2"
                    value={whPutaway.serialNumbers}
                    onChange={(e) => setWhPutaway({ ...whPutaway, serialNumbers: e.target.value })}
                  />
                  <Button size="sm" className="h-8 w-full text-xs" onClick={submitPutaway}>
                    Putaway
                  </Button>
                </div>

                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Pick</h3>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={whPick.itemCode}
                    onValueChange={(v) => setWhPick({ ...whPick, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Qty</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    min={1}
                    value={whPick.quantity}
                    onChange={(e) => setWhPick({ ...whPick, quantity: e.target.value })}
                  />
                  <Label className="text-xs">From location</Label>
                  <Select
                    value={whPick.locationId}
                    onValueChange={(v) => setWhPick({ ...whPick, locationId: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Location" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Button size="sm" className="h-8 w-full text-xs" onClick={submitPick}>
                    Pick
                  </Button>
                </div>
              </div>

              <div className="space-y-2 rounded-lg border p-4">
                <h3 className="text-sm font-medium">Stock by location</h3>
                <div className="flex flex-wrap gap-2">
                  <Select value={stockLocationId} onValueChange={setStockLocationId}>
                    <SelectTrigger className="h-8 w-48 text-xs">
                      <SelectValue placeholder="Location" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code} — {l.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Button size="sm" className="h-8 text-xs" onClick={loadLocationStock}>
                    Show stock
                  </Button>
                  <ColumnCustomizer
                    defs={stockCols.defs}
                    prefs={stockCols.prefs}
                    onToggle={stockCols.setVisible}
                    onReorder={stockCols.reorder}
                    onReset={stockCols.reset}
                  />
                </div>
                {locationStock.length > 0 && (
                  <Table>
                    <TableHeader>
                      <TableRow>
                        {stockCols.columns.map((c) => (
                          <TableHead key={c.id}>{c.label}</TableHead>
                        ))}
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {locationStock.map((p) => (
                        <TableRow key={p.id}>
                          {stockCols.columns.map((c) => {
                            if (c.id === "sku")
                              return (
                                <TableCell key={c.id} className="font-mono text-xs">
                                  {p.itemCode}
                                </TableCell>
                              );
                            if (c.id === "onHand")
                              return <TableCell key={c.id}>{p.onHand}</TableCell>;
                            if (c.id === "reserved")
                              return <TableCell key={c.id}>{p.reserved}</TableCell>;
                            if (c.id === "available")
                              return <TableCell key={c.id}>{p.available}</TableCell>;
                            return null;
                          })}
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                )}
              </div>
            </TabsContent>

            <TabsContent value="waves" className="space-y-4">
              <div className="grid gap-4 lg:grid-cols-2">
                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Create pick wave</h3>
                  <Label className="text-xs">Default from location (optional)</Label>
                  <Select
                    value={waveForm.fromLocationId || "__none__"}
                    onValueChange={(v) =>
                      setWaveForm({
                        ...waveForm,
                        fromLocationId: v === "__none__" ? "" : v,
                      })
                    }
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="From location" />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="__none__">Item default / line location</SelectItem>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={waveForm.itemCode}
                    onValueChange={(v) => setWaveForm({ ...waveForm, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <div className="grid grid-cols-2 gap-2">
                    <div>
                      <Label className="text-xs">Qty</Label>
                      <Input
                        className="h-8 text-xs"
                        type="number"
                        min={1}
                        value={waveForm.quantity}
                        onChange={(e) => setWaveForm({ ...waveForm, quantity: e.target.value })}
                      />
                    </div>
                    <div>
                      <Label className="text-xs">Line location</Label>
                      <Select
                        value={waveForm.locationId || "__none__"}
                        onValueChange={(v) =>
                          setWaveForm({
                            ...waveForm,
                            locationId: v === "__none__" ? "" : v,
                          })
                        }
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue placeholder="Loc" />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="__none__">Default</SelectItem>
                          {locations.filter((l) => l.active).map((l) => (
                            <SelectItem key={l.id} value={String(l.id)}>
                              {l.code}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </div>
                  </div>
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      className="h-8 flex-1 text-xs"
                      disabled={!waveForm.itemCode}
                      onClick={addWaveDraftLine}
                    >
                      <Plus className="mr-1 h-3.5 w-3.5" /> Add line
                    </Button>
                    <Button
                      size="sm"
                      className="h-8 flex-1 text-xs"
                      disabled={!waveForm.itemCode && waveDraftLines.length === 0}
                      onClick={createWaveAction}
                    >
                      Create wave
                    </Button>
                  </div>
                  {waveDraftLines.length > 0 && (
                    <div className="space-y-1 rounded-md bg-muted/40 p-2 text-[11px]">
                      {waveDraftLines.map((l, idx) => (
                        <div key={`${l.itemCode}-${idx}`} className="flex justify-between gap-2 font-mono">
                          <span>
                            {l.itemCode} × {l.quantity}
                            {l.locationId ? ` @${l.locationId}` : ""}
                          </span>
                          <button
                            type="button"
                            className="text-muted-foreground hover:text-foreground"
                            onClick={() =>
                              setWaveDraftLines(waveDraftLines.filter((_, i) => i !== idx))
                            }
                          >
                            remove
                          </button>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Putaway suggestion</h3>
                  <Label className="text-xs">Item code</Label>
                  <div className="flex gap-2">
                    <Input
                      className="h-8 font-mono text-xs"
                      placeholder="e.g. IT-001"
                      value={putawayCode}
                      onChange={(e) => setPutawayCode(e.target.value)}
                      onKeyDown={(e) => e.key === "Enter" && runPutawaySuggestion()}
                    />
                    <Button size="sm" className="h-8 text-xs" onClick={runPutawaySuggestion}>
                      <Search className="mr-1 h-3.5 w-3.5" /> Suggest
                    </Button>
                  </div>
                  {putawaySuggestion && (
                    <div className="rounded-md bg-muted/50 p-3 text-xs space-y-2">
                      <div className="font-medium">
                        Suggested: {putawaySuggestion.suggestedLocationCode || "—"}
                        {putawaySuggestion.suggestedLocationName
                          ? ` — ${putawaySuggestion.suggestedLocationName}`
                          : ""}
                      </div>
                      <div className="text-muted-foreground">
                        Strategy: {putawaySuggestion.strategy || "—"}
                      </div>
                      <Button
                        size="sm"
                        className="h-7 text-xs"
                        disabled={!putawaySuggestion.suggestedLocationId}
                        onClick={() => applyPutawaySuggestion()}
                      >
                        Apply to putaway form
                      </Button>
                      {(putawaySuggestion.candidates || []).length > 0 && (
                        <div className="mt-1 flex flex-wrap gap-1.5">
                          {putawaySuggestion.candidates.map((c: any) => (
                            <button
                              key={c.locationId}
                              type="button"
                              className="rounded border bg-background px-2 py-0.5 font-mono text-[11px] hover:bg-accent"
                              onClick={() => applyPutawaySuggestion(c.locationId)}
                            >
                              {c.code}: {c.onHand}
                            </button>
                          ))}
                        </div>
                      )}
                    </div>
                  )}
                </div>
              </div>

              <div className="space-y-2 rounded-lg border p-4">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-medium">Waves</h3>
                  <Button size="sm" variant="outline" className="h-8 text-xs" onClick={loadWaves}>
                    Refresh
                  </Button>
                </div>
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Wave #</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead>Created</TableHead>
                      <TableHead />
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {waves.map((w) => (
                      <TableRow key={w.id}>
                        <TableCell className="font-mono text-xs">{w.waveNumber}</TableCell>
                        <TableCell className="text-xs">{w.status}</TableCell>
                        <TableCell className="text-xs">
                          {w.createdAt ? new Date(w.createdAt).toLocaleString() : "—"}
                        </TableCell>
                        <TableCell className="space-x-1 text-right">
                          <Button
                            size="sm"
                            variant="ghost"
                            className="h-7 text-[11px]"
                            onClick={() => openWaveLines(w.id)}
                          >
                            Lines
                          </Button>
                          {(w.status === "OPEN" || w.status === "PICKING") && (
                            <Button
                              size="sm"
                              className="h-7 text-[11px]"
                              onClick={() => executeWaveAction(w.id)}
                            >
                              Execute
                            </Button>
                          )}
                          {(w.status === "OPEN" || w.status === "PICKING" || w.status === "COMPLETED") && (
                            <Button
                              size="sm"
                              variant="ghost"
                              className="h-7 text-[11px]"
                              onClick={async () => {
                                try {
                                  const tasks = await inventoryApi.createWaveTasks(w.id);
                                  toast({
                                    title: `Created ${Array.isArray(tasks) ? tasks.length : 0} pick task(s)`,
                                  });
                                } catch (e) {
                                  toast({
                                    title: "Task create failed",
                                    description: e instanceof Error ? e.message : "Error",
                                    variant: "destructive",
                                  });
                                }
                              }}
                            >
                              Tasks
                            </Button>
                          )}
                          {w.status === "OPEN" && (
                            <Button
                              size="sm"
                              variant="ghost"
                              className="h-7 text-[11px]"
                              onClick={() => cancelWaveAction(w.id)}
                            >
                              Cancel
                            </Button>
                          )}
                          {w.status === "COMPLETED" && (
                            <Button
                              size="sm"
                              variant="outline"
                              className="h-7 text-[11px]"
                              onClick={() => packFromWaveAction(w.id)}
                            >
                              Pack
                            </Button>
                          )}
                        </TableCell>
                      </TableRow>
                    ))}
                    {waves.length === 0 && (
                      <TableRow>
                        <TableCell colSpan={4} className="py-6 text-center text-xs text-muted-foreground">
                          No waves yet.
                        </TableCell>
                      </TableRow>
                    )}
                  </TableBody>
                </Table>
                {activeWaveId && (
                  <div className="mt-3 space-y-2 rounded-md border p-3">
                    <p className="text-xs font-medium">Wave #{activeWaveId} lines</p>
                    <Table>
                      <TableHeader>
                        <TableRow>
                          <TableHead>SKU</TableHead>
                          <TableHead>Qty</TableHead>
                          <TableHead>Location</TableHead>
                          <TableHead>Picked</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {waveLines.map((line) => (
                          <TableRow key={line.id}>
                            <TableCell className="font-mono text-xs">{line.itemCode}</TableCell>
                            <TableCell className="text-xs">{line.quantity}</TableCell>
                            <TableCell className="text-xs">{line.locationId ?? "—"}</TableCell>
                            <TableCell className="text-xs">{line.picked ? "Yes" : "No"}</TableCell>
                          </TableRow>
                        ))}
                        {waveLines.length === 0 && (
                          <TableRow>
                            <TableCell colSpan={4} className="py-4 text-center text-xs text-muted-foreground">
                              No lines
                            </TableCell>
                          </TableRow>
                        )}
                      </TableBody>
                    </Table>
                  </div>
                )}
              </div>

              <div className="space-y-2 rounded-lg border p-4">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-medium">Packs</h3>
                  <Button size="sm" variant="outline" className="h-8 text-xs" onClick={loadPacks}>
                    Refresh
                  </Button>
                </div>
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Pack #</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead>Created</TableHead>
                      <TableHead />
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {packs.map((p) => (
                      <TableRow key={p.id}>
                        <TableCell className="font-mono text-xs">{p.packNumber}</TableCell>
                        <TableCell className="text-xs">{p.status}</TableCell>
                        <TableCell className="text-xs">
                          {p.createdAt ? new Date(p.createdAt).toLocaleString() : "—"}
                        </TableCell>
                        <TableCell className="space-x-1 text-right">
                          <Button
                            size="sm"
                            variant="ghost"
                            className="h-7 text-[11px]"
                            onClick={() => openPackLines(p.id)}
                          >
                            Lines
                          </Button>
                          {p.status === "OPEN" && (
                            <Button
                              size="sm"
                              className="h-7 text-[11px]"
                              onClick={() => markPackedAction(p.id)}
                            >
                              Pack all
                            </Button>
                          )}
                          {p.status === "PACKED" && (
                            <Button
                              size="sm"
                              variant="outline"
                              className="h-7 text-[11px]"
                              onClick={() => shipPackAction(p.id)}
                            >
                              Ship
                            </Button>
                          )}
                        </TableCell>
                      </TableRow>
                    ))}
                    {packs.length === 0 && (
                      <TableRow>
                        <TableCell colSpan={4} className="py-6 text-center text-xs text-muted-foreground">
                          No packs yet.
                        </TableCell>
                      </TableRow>
                    )}
                  </TableBody>
                </Table>
                {activePackId && (
                  <div className="mt-3 space-y-2 rounded-md border p-3">
                    <p className="text-xs font-medium">
                      Pack #{activePackId} validation — scan SKU/barcode or confirm each line
                    </p>
                    <div className="flex gap-2">
                      <Input
                        className="h-8 font-mono text-xs"
                        placeholder="Scan item / barcode"
                        value={packScan}
                        onChange={(e) => setPackScan(e.target.value)}
                        onKeyDown={(e) => e.key === "Enter" && scanConfirmPack()}
                      />
                      <Button size="sm" className="h-8 text-xs" onClick={scanConfirmPack}>
                        Confirm scan
                      </Button>
                    </div>
                    <Table>
                      <TableHeader>
                        <TableRow>
                          <TableHead>SKU</TableHead>
                          <TableHead>Qty</TableHead>
                          <TableHead>Packed</TableHead>
                          <TableHead />
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {packLines.map((line) => (
                          <TableRow key={line.id}>
                            <TableCell className="font-mono text-xs">{line.itemCode}</TableCell>
                            <TableCell className="text-xs">{line.quantity}</TableCell>
                            <TableCell className="text-xs">{line.packed ? "Yes" : "No"}</TableCell>
                            <TableCell className="text-right">
                              {!line.packed && (
                                <Button
                                  size="sm"
                                  variant="outline"
                                  className="h-7 text-[11px]"
                                  onClick={() => confirmPackLineAction(line.id)}
                                >
                                  Confirm
                                </Button>
                              )}
                            </TableCell>
                          </TableRow>
                        ))}
                        {packLines.length === 0 && (
                          <TableRow>
                            <TableCell colSpan={4} className="py-4 text-center text-xs text-muted-foreground">
                              No lines
                            </TableCell>
                          </TableRow>
                        )}
                      </TableBody>
                    </Table>
                  </div>
                )}
              </div>
            </TabsContent>

            <TabsContent value="counts" className="space-y-4">
              <div className="flex flex-wrap items-end gap-2 rounded-lg border p-4">
                <div>
                  <Label className="text-xs">Location to count</Label>
                  <Select value={cycleLocationId} onValueChange={setCycleLocationId}>
                    <SelectTrigger className="h-8 w-56 text-xs">
                      <SelectValue placeholder="Location" />
                    </SelectTrigger>
                    <SelectContent>
                      {locations.filter((l) => l.active).map((l) => (
                        <SelectItem key={l.id} value={String(l.id)}>
                          {l.code} — {l.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <Button
                  size="sm"
                  className="h-8 text-xs"
                  disabled={!cycleLocationId}
                  onClick={startCycleCount}
                >
                  Start count
                </Button>
              </div>

              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>ID</TableHead>
                    <TableHead>Location</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Submitted</TableHead>
                    <TableHead>Posted</TableHead>
                    <TableHead />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {cycleCounts.map((c) => (
                    <TableRow key={c.id}>
                      <TableCell className="font-mono text-xs">#{c.id}</TableCell>
                      <TableCell className="text-xs">{c.locationId}</TableCell>
                      <TableCell className="text-xs">{c.status}</TableCell>
                      <TableCell className="text-xs">
                        {c.submittedAt ? new Date(c.submittedAt).toLocaleString() : "—"}
                      </TableCell>
                      <TableCell className="text-xs">
                        {c.postedAt ? new Date(c.postedAt).toLocaleString() : "—"}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          size="sm"
                          variant="outline"
                          className="h-7 text-[11px]"
                          onClick={() => openCycleCount(c.id)}
                        >
                          Open
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>

              {activeCountId && (
                <div className="space-y-3 rounded-lg border p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-medium">Count #{activeCountId} lines</h3>
                    <div className="flex gap-2">
                      <Button size="sm" className="h-8 text-xs" onClick={submitCycleCount}>
                        Submit counts
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        className="h-8 text-xs"
                        onClick={postCycleCount}
                      >
                        Post variances
                      </Button>
                    </div>
                  </div>
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>SKU</TableHead>
                        <TableHead>System</TableHead>
                        <TableHead>Counted</TableHead>
                        <TableHead>Lot #</TableHead>
                        <TableHead>Serial</TableHead>
                        <TableHead>Variance</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {cycleLines.map((line) => (
                        <TableRow key={line.id}>
                          <TableCell className="font-mono text-xs">{line.itemCode}</TableCell>
                          <TableCell className="text-xs">{line.systemQuantity}</TableCell>
                          <TableCell>
                            <Input
                              className="h-8 w-24 text-xs"
                              type="number"
                              value={countedMap[String(line.id)] ?? ""}
                              onChange={(e) =>
                                setCountedMap({
                                  ...countedMap,
                                  [String(line.id)]: e.target.value,
                                })
                              }
                            />
                          </TableCell>
                          <TableCell>
                            <Input
                              className="h-8 w-28 font-mono text-xs"
                              placeholder="Lot"
                              value={cycleLotMap[String(line.id)] ?? line.lotNumber ?? ""}
                              onChange={(e) =>
                                setCycleLotMap({
                                  ...cycleLotMap,
                                  [String(line.id)]: e.target.value,
                                })
                              }
                            />
                          </TableCell>
                          <TableCell>
                            <Input
                              className="h-8 w-28 font-mono text-xs"
                              placeholder="Serial"
                              value={cycleSerialMap[String(line.id)] ?? line.serialNumber ?? ""}
                              onChange={(e) =>
                                setCycleSerialMap({
                                  ...cycleSerialMap,
                                  [String(line.id)]: e.target.value,
                                })
                              }
                            />
                          </TableCell>
                          <TableCell className="text-xs">
                            {line.variance != null ? line.variance : "—"}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>
              )}
            </TabsContent>

            <TabsContent value="lots" className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="text-sm text-muted-foreground">
                  Lots / serials · FEFO uses ACTIVE only · Quarantine/Hold/Recall block issue
                </p>
                <div className="flex gap-2">
                  <Button
                    size="sm"
                    variant="outline"
                    className="h-8 text-xs"
                    onClick={async () => {
                      try {
                        const r = await inventoryApi.applyExpiryHolds();
                        toast({ title: `Expired ${r.expiredLots ?? 0} lot(s)` });
                        await loadLots();
                      } catch (e) {
                        toast({
                          title: "Expiry hold failed",
                          description: e instanceof Error ? e.message : "Error",
                          variant: "destructive",
                        });
                      }
                    }}
                  >
                    Apply expiry holds
                  </Button>
                  <Button size="sm" variant="outline" className="h-8 text-xs" onClick={loadLots}>
                    Refresh
                  </Button>
                </div>
              </div>
              <div className="grid gap-2 rounded-lg border p-3 md:grid-cols-4">
                <Input
                  className="h-8 text-xs"
                  placeholder="Trace lot #"
                  value={traceQuery.lotNumber}
                  onChange={(e) => setTraceQuery({ ...traceQuery, lotNumber: e.target.value, serial: "" })}
                />
                <Input
                  className="h-8 text-xs"
                  placeholder="Trace serial"
                  value={traceQuery.serial}
                  onChange={(e) => setTraceQuery({ ...traceQuery, serial: e.target.value, lotNumber: "" })}
                />
                <Button
                  size="sm"
                  className="h-8 text-xs"
                  onClick={async () => {
                    try {
                      const data = await inventoryApi.trace({
                        lotNumber: traceQuery.lotNumber || undefined,
                        serial: traceQuery.serial || undefined,
                      });
                      setTraceResult(data);
                    } catch (e) {
                      toast({
                        title: "Trace failed",
                        description: e instanceof Error ? e.message : "Error",
                        variant: "destructive",
                      });
                    }
                  }}
                >
                  Trace recall
                </Button>
                <Button
                  size="sm"
                  variant="destructive"
                  className="h-8 text-xs"
                  disabled={!traceQuery.lotNumber && !traceQuery.serial}
                  onClick={async () => {
                    try {
                      if (traceQuery.lotNumber) {
                        await inventoryApi.recallLot(traceQuery.lotNumber);
                        toast({ title: "Lot recalled" });
                      } else if (traceQuery.serial) {
                        await inventoryApi.recallSerial(traceQuery.serial);
                        toast({ title: "Serial recalled" });
                      }
                      await loadLots();
                    } catch (e) {
                      toast({
                        title: "Recall failed",
                        description: e instanceof Error ? e.message : "Error",
                        variant: "destructive",
                      });
                    }
                  }}
                >
                  Mark recalled
                </Button>
              </div>
              {traceResult && (
                <div className="rounded-lg border p-3 text-xs space-y-2">
                  <p className="font-medium">
                    Trace {traceResult.queryType}: {traceResult.queryValue} ·{" "}
                    {(traceResult.movements || []).length} movement(s)
                  </p>
                  <div className="max-h-40 overflow-auto">
                    {(traceResult.movements || []).map((m: any) => (
                      <div key={m.id} className="font-mono text-[11px] text-muted-foreground">
                        {m.createdAt} · {m.movementType} · {m.itemCode} · Δ{m.quantityDelta} · loc{" "}
                        {m.locationId}
                      </div>
                    ))}
                    {(traceResult.movements || []).length === 0 && (
                      <p className="text-muted-foreground">No movements found for this identity.</p>
                    )}
                  </div>
                </div>
              )}
              {expiringLots.length > 0 && (
                <div className="rounded-md border border-amber-200 bg-amber-50/50 p-3 text-xs text-amber-800">
                  {expiringLots.length} lot(s) expiring within 30 days
                </div>
              )}
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>SKU</TableHead>
                    <TableHead>Lot #</TableHead>
                    <TableHead>Qty</TableHead>
                    <TableHead>Location</TableHead>
                    <TableHead>Expiry</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {lots.map((lot) => {
                    const expiring = expiringLots.some((e) => e.id === lot.id);
                    return (
                      <TableRow
                        key={lot.id}
                        className={expiring ? "bg-amber-50/60" : undefined}
                      >
                        <TableCell className="font-mono text-xs">{lot.itemCode}</TableCell>
                        <TableCell className="font-mono text-xs">{lot.lotNumber}</TableCell>
                        <TableCell className="text-xs">{lot.quantity}</TableCell>
                        <TableCell className="text-xs">{lot.locationId ?? "—"}</TableCell>
                        <TableCell className="text-xs">{lot.expiryDate || "—"}</TableCell>
                        <TableCell className="text-xs">{lot.status}</TableCell>
                        <TableCell className="space-x-1">
                          {lot.status === "QUARANTINE" || lot.status === "HOLD" ? (
                            <Button
                              size="sm"
                              variant="outline"
                              className="h-7 text-xs"
                              onClick={async () => {
                                await inventoryApi.updateLotStatus(lot.id, "ACTIVE");
                                await loadLots();
                              }}
                            >
                              Release
                            </Button>
                          ) : lot.status === "ACTIVE" ? (
                            <>
                              <Button
                                size="sm"
                                variant="ghost"
                                className="h-7 text-xs"
                                onClick={async () => {
                                  await inventoryApi.updateLotStatus(lot.id, "QUARANTINE");
                                  await loadLots();
                                }}
                              >
                                Quarantine
                              </Button>
                              <Button
                                size="sm"
                                variant="ghost"
                                className="h-7 text-xs"
                                onClick={async () => {
                                  await inventoryApi.updateLotStatus(lot.id, "HOLD");
                                  await loadLots();
                                }}
                              >
                                Hold
                              </Button>
                            </>
                          ) : null}
                        </TableCell>
                      </TableRow>
                    );
                  })}
                  {lots.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={7} className="py-8 text-center text-xs text-muted-foreground">
                        No lots recorded yet. Receive stock with a lot number to populate this.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
              {serials.length > 0 && (
                <div className="space-y-2">
                  <h3 className="text-sm font-medium">Serials</h3>
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>SKU</TableHead>
                        <TableHead>Serial</TableHead>
                        <TableHead>Location</TableHead>
                        <TableHead>Status</TableHead>
                        <TableHead></TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {serials.slice(0, 50).map((s) => (
                        <TableRow key={s.id}>
                          <TableCell className="font-mono text-xs">{s.itemCode}</TableCell>
                          <TableCell className="font-mono text-xs">{s.serial}</TableCell>
                          <TableCell className="text-xs">{s.locationId ?? "—"}</TableCell>
                          <TableCell className="text-xs">{s.status}</TableCell>
                          <TableCell>
                            {s.status === "QUARANTINE" || s.status === "HOLD" ? (
                              <Button
                                size="sm"
                                variant="outline"
                                className="h-7 text-xs"
                                onClick={async () => {
                                  await inventoryApi.updateSerialStatus(s.id, "IN_STOCK");
                                  await loadLots();
                                }}
                              >
                                Release
                              </Button>
                            ) : s.status === "IN_STOCK" ? (
                              <Button
                                size="sm"
                                variant="ghost"
                                className="h-7 text-xs"
                                onClick={async () => {
                                  await inventoryApi.updateSerialStatus(s.id, "QUARANTINE");
                                  await loadLots();
                                }}
                              >
                                Quarantine
                              </Button>
                            ) : null}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>
              )}
            </TabsContent>

            <TabsContent value="kits" className="space-y-4">
              <div className="grid gap-4 rounded-lg border p-4 md:grid-cols-2">
                <div className="space-y-2">
                  <Label className="text-xs">Kit item</Label>
                  <Select
                    value={kitItemId}
                    onValueChange={(v) => {
                      setKitItemId(v);
                      setKitBom([]);
                    }}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Select kit SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items
                        .filter((i) => (i.itemType || "").toUpperCase() === "KIT")
                        .map((i) => (
                          <SelectItem key={i.id} value={String(i.id)}>
                            {i.itemCode} — {i.name}
                          </SelectItem>
                        ))}
                    </SelectContent>
                  </Select>
                  <div className="flex gap-2">
                    <Button size="sm" className="h-8 text-xs" disabled={!kitItemId} onClick={loadKitBom}>
                      Load BOM
                    </Button>
                    <Input
                      className="h-8 w-20 text-xs"
                      type="number"
                      min={1}
                      value={kitAssembleQty}
                      onChange={(e) => setKitAssembleQty(e.target.value)}
                    />
                    <Button
                      size="sm"
                      variant="outline"
                      className="h-8 text-xs"
                      disabled={!kitItemId}
                      onClick={assembleKit}
                    >
                      Assemble
                    </Button>
                  </div>
                </div>
                <div className="space-y-2">
                  <Label className="text-xs">Add component to BOM</Label>
                  <Select
                    value={bomDraft.componentItemCode}
                    onValueChange={(v) => setBomDraft({ ...bomDraft, componentItemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Component SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items
                        .filter((i) => (i.itemType || "").toUpperCase() !== "KIT")
                        .map((i) => (
                          <SelectItem key={i.id} value={i.itemCode}>
                            {i.itemCode}
                          </SelectItem>
                        ))}
                    </SelectContent>
                  </Select>
                  <div className="flex gap-2">
                    <Input
                      className="h-8 w-24 text-xs"
                      type="number"
                      min={1}
                      value={bomDraft.quantityPerKit}
                      onChange={(e) =>
                        setBomDraft({ ...bomDraft, quantityPerKit: e.target.value })
                      }
                    />
                    <Button
                      size="sm"
                      className="h-8 text-xs"
                      disabled={!kitItemId || !bomDraft.componentItemCode}
                      onClick={saveKitBom}
                    >
                      Add to BOM
                    </Button>
                  </div>
                </div>
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Component</TableHead>
                    <TableHead>Qty per kit</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {kitBom.map((c) => (
                    <TableRow key={c.id || c.componentItemCode}>
                      <TableCell className="font-mono text-xs">{c.componentItemCode}</TableCell>
                      <TableCell className="text-xs">{c.quantityPerKit}</TableCell>
                    </TableRow>
                  ))}
                  {kitBom.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={2} className="py-6 text-center text-xs text-muted-foreground">
                        Select a kit and load or build its BOM. Seed kit: KIT-DESK-01
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="on-order" className="space-y-4">
              <div className="flex items-center justify-between">
                <p className="text-xs text-muted-foreground">
                  Expected inbound from approved POs. Does not reduce available stock until received.
                </p>
                <Button size="sm" variant="outline" className="h-8 text-xs" onClick={() => loadOnOrder()}>
                  Refresh
                </Button>
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>PO</TableHead>
                    <TableHead>SKU</TableHead>
                    <TableHead>Ordered</TableHead>
                    <TableHead>Received</TableHead>
                    <TableHead>Remaining</TableHead>
                    <TableHead>Unit cost</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead></TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {onOrderLines.map((l) => (
                    <TableRow key={l.id}>
                      <TableCell className="font-mono text-xs">#{l.poId}</TableCell>
                      <TableCell className="font-mono text-xs">{l.itemCode}</TableCell>
                      <TableCell className="text-xs">{l.qtyOrdered}</TableCell>
                      <TableCell className="text-xs">{l.qtyReceived}</TableCell>
                      <TableCell className="text-xs font-medium">{l.qtyRemaining}</TableCell>
                      <TableCell className="text-xs">{l.unitCost ?? "—"}</TableCell>
                      <TableCell className="text-xs">{l.status}</TableCell>
                      <TableCell>
                        <Button
                          size="sm"
                          variant="outline"
                          className="h-7 text-xs"
                          onClick={() => receiveFromSupplyLine(l)}
                        >
                          Receive
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                  {onOrderLines.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={8} className="py-8 text-center text-xs text-muted-foreground">
                        No open purchase supply. Approve a PO with item codes to populate on-order.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="reservations" className="space-y-4">
              <div className="grid gap-3 rounded-lg border p-4 md:grid-cols-5">
                <div>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={resForm.itemCode || undefined}
                    onValueChange={(v) => setResForm({ ...resForm, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Select SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode} — avail {i.available ?? i.quantity - (i.reservedQuantity || 0)}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">Quantity</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    min={1}
                    value={resForm.quantity}
                    onChange={(e) => setResForm({ ...resForm, quantity: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Location (optional)</Label>
                  <Select
                    value={resForm.locationId || "__default__"}
                    onValueChange={(v) =>
                      setResForm({ ...resForm, locationId: v === "__default__" ? "" : v })
                    }
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Item default" />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="__default__">Item default</SelectItem>
                      {locations
                        .filter((l) => l.active !== false)
                        .map((l) => (
                          <SelectItem key={l.id} value={String(l.id)}>
                            {l.code} — {l.name}
                          </SelectItem>
                        ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">Status filter</Label>
                  <Select
                    value={resStatusFilter}
                    onValueChange={(v) => setResStatusFilter(v)}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {["ACTIVE", "RELEASED", "FULFILLED", "CANCELLED", "ALL"].map((s) => (
                        <SelectItem key={s} value={s}>
                          {s}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div className="flex items-end gap-2">
                  <Button
                    size="sm"
                    className="h-8 flex-1 text-xs"
                    disabled={!resForm.itemCode}
                    onClick={createReservation}
                  >
                    <Plus className="mr-1 h-3.5 w-3.5" /> Reserve
                  </Button>
                  <Button
                    size="sm"
                    variant="outline"
                    className="h-8 text-xs"
                    onClick={() => loadReservations()}
                  >
                    Refresh
                  </Button>
                </div>
              </div>
              <div className="flex justify-end">
                <ColumnCustomizer
                  defs={resCols.defs}
                  prefs={resCols.prefs}
                  onToggle={resCols.setVisible}
                  onReorder={resCols.reorder}
                  onReset={resCols.reset}
                />
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    {resCols.columns.map((c) => (
                      <TableHead key={c.id}>{c.label}</TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {reservations.map((r) => (
                    <TableRow key={r.id}>
                      {resCols.columns.map((c) => {
                        if (c.id === "id")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              #{r.id}
                            </TableCell>
                          );
                        if (c.id === "sku")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              {r.itemCode}
                            </TableCell>
                          );
                        if (c.id === "qty")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {r.quantity}
                            </TableCell>
                          );
                        if (c.id === "ref")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {r.referenceType}
                              {r.referenceId != null ? ` #${r.referenceId}` : ""}
                            </TableCell>
                          );
                        if (c.id === "status")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {r.status}
                            </TableCell>
                          );
                        if (c.id === "created")
                          return (
                            <TableCell key={c.id} className="text-xs text-muted-foreground">
                              {r.createdAt
                                ? new Date(r.createdAt).toLocaleString()
                                : "—"}
                            </TableCell>
                          );
                        if (c.id === "actions")
                          return (
                            <TableCell key={c.id}>
                              {r.status === "ACTIVE" && (
                                <Button
                                  size="sm"
                                  variant="ghost"
                                  className="h-7 text-xs"
                                  onClick={() => releaseReservation(r.id)}
                                >
                                  Release
                                </Button>
                              )}
                            </TableCell>
                          );
                        return null;
                      })}
                    </TableRow>
                  ))}
                  {reservations.length === 0 && (
                    <TableRow>
                      <TableCell
                        colSpan={resCols.columns.length}
                        className="py-8 text-center text-xs text-muted-foreground"
                      >
                        No reservations. Reserve stock manually or approve a PO to create one.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="attributes" className="space-y-4">
              <div className="grid gap-4 lg:grid-cols-2">
                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Custom attribute definitions (items)</h3>
                  <Label className="text-xs">Key</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={attrForm.attrKey}
                    onChange={(e) => setAttrForm({ ...attrForm, attrKey: e.target.value })}
                    placeholder="e.g. color"
                  />
                  <Label className="text-xs">Label</Label>
                  <Input
                    className="h-8 text-xs"
                    value={attrForm.label}
                    onChange={(e) => setAttrForm({ ...attrForm, label: e.target.value })}
                    placeholder="e.g. Color"
                  />
                  <Label className="text-xs">Data type</Label>
                  <Select
                    value={attrForm.dataType}
                    onValueChange={(v) => setAttrForm({ ...attrForm, dataType: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {["STRING", "NUMBER", "BOOLEAN", "DATE", "SELECT"].map((t) => (
                        <SelectItem key={t} value={t}>
                          {t}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  {attrForm.dataType === "SELECT" && (
                    <>
                      <Label className="text-xs">Options (comma-separated)</Label>
                      <Input
                        className="h-8 text-xs"
                        placeholder="Red, Green, Blue"
                        value={attrForm.options}
                        onChange={(e) => setAttrForm({ ...attrForm, options: e.target.value })}
                      />
                    </>
                  )}
                  <label className="flex items-center gap-2 text-xs">
                    <input
                      type="checkbox"
                      checked={attrForm.required}
                      onChange={(e) => setAttrForm({ ...attrForm, required: e.target.checked })}
                    />
                    Required
                  </label>
                  <Button
                    size="sm"
                    className="h-8 w-full text-xs"
                    disabled={!attrForm.attrKey.trim()}
                    onClick={createAttributeDef}
                  >
                    <Plus className="mr-1 h-3.5 w-3.5" /> Add attribute
                  </Button>

                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Key</TableHead>
                        <TableHead>Label</TableHead>
                        <TableHead>Type</TableHead>
                        <TableHead>Required</TableHead>
                        <TableHead />
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {attributeDefs.map((a) => (
                        <TableRow key={a.id}>
                          <TableCell className="font-mono text-xs">{a.attrKey}</TableCell>
                          <TableCell className="text-xs">{a.label || "—"}</TableCell>
                          <TableCell className="text-xs">{a.dataType}</TableCell>
                          <TableCell className="text-xs">{a.required ? "Yes" : "No"}</TableCell>
                          <TableCell className="text-right">
                            <Button
                              size="sm"
                              variant="ghost"
                              className="h-7 px-2 text-xs text-red-600"
                              onClick={() => deleteAttributeDefAction(a.id)}
                            >
                              <Ban className="h-3 w-3" />
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))}
                      {attributeDefs.length === 0 && (
                        <TableRow>
                          <TableCell colSpan={5} className="py-6 text-center text-xs text-muted-foreground">
                            No custom attributes defined yet.
                          </TableCell>
                        </TableRow>
                      )}
                    </TableBody>
                  </Table>
                </div>

                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Item attribute values</h3>
                  <Label className="text-xs">Item</Label>
                  <Select value={attrItemId} onValueChange={loadItemAttributeValues}>
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Select item" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={String(i.id)}>
                          {i.itemCode} — {i.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>

                  {attrItemId && (
                    <div className="space-y-2">
                      {attributeDefs.length === 0 && (
                        <p className="text-xs text-muted-foreground">
                          Define attributes on the left to set values here.
                        </p>
                      )}
                      {attributeDefs.map((a) => {
                        const opts: string[] = (() => {
                          try {
                            return a.optionsJson ? JSON.parse(a.optionsJson) : a.options || [];
                          } catch {
                            return [];
                          }
                        })();
                        return (
                          <div key={a.id}>
                            <Label className="text-xs">
                              {a.label || a.attrKey}
                              {a.required ? " *" : ""}
                            </Label>
                            {a.dataType === "BOOLEAN" ? (
                              <Select
                                value={itemAttrValues[a.attrKey] ?? ""}
                                onValueChange={(v) =>
                                  setItemAttrValues({ ...itemAttrValues, [a.attrKey]: v })
                                }
                              >
                                <SelectTrigger className="h-8 text-xs">
                                  <SelectValue placeholder="—" />
                                </SelectTrigger>
                                <SelectContent>
                                  <SelectItem value="true">true</SelectItem>
                                  <SelectItem value="false">false</SelectItem>
                                </SelectContent>
                              </Select>
                            ) : a.dataType === "SELECT" ? (
                              <Select
                                value={itemAttrValues[a.attrKey] ?? ""}
                                onValueChange={(v) =>
                                  setItemAttrValues({ ...itemAttrValues, [a.attrKey]: v })
                                }
                              >
                                <SelectTrigger className="h-8 text-xs">
                                  <SelectValue placeholder="Select…" />
                                </SelectTrigger>
                                <SelectContent>
                                  {opts.map((o) => (
                                    <SelectItem key={o} value={o}>
                                      {o}
                                    </SelectItem>
                                  ))}
                                </SelectContent>
                              </Select>
                            ) : (
                              <Input
                                className="h-8 text-xs"
                                type={
                                  a.dataType === "NUMBER"
                                    ? "number"
                                    : a.dataType === "DATE"
                                      ? "date"
                                      : "text"
                                }
                                value={itemAttrValues[a.attrKey] ?? ""}
                                onChange={(e) =>
                                  setItemAttrValues({
                                    ...itemAttrValues,
                                    [a.attrKey]: e.target.value,
                                  })
                                }
                              />
                            )}
                          </div>
                        );
                      })}
                      <Button
                        size="sm"
                        className="h-8 w-full text-xs"
                        disabled={attributeDefs.length === 0}
                        onClick={saveItemAttributeValues}
                      >
                        Save values
                      </Button>
                    </div>
                  )}
                </div>
              </div>

              <div className="grid gap-4 lg:grid-cols-2">
                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">UOM conversions</h3>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={uomForm.itemId}
                    onValueChange={(v) => setUomForm({ ...uomForm, itemId: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={String(i.id)}>
                          {i.itemCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <div className="grid grid-cols-3 gap-2">
                    <div>
                      <Label className="text-xs">From</Label>
                      <Input
                        className="h-8 font-mono text-xs"
                        value={uomForm.fromUom}
                        onChange={(e) => setUomForm({ ...uomForm, fromUom: e.target.value })}
                      />
                    </div>
                    <div>
                      <Label className="text-xs">To</Label>
                      <Input
                        className="h-8 font-mono text-xs"
                        value={uomForm.toUom}
                        onChange={(e) => setUomForm({ ...uomForm, toUom: e.target.value })}
                      />
                    </div>
                    <div>
                      <Label className="text-xs">Factor</Label>
                      <Input
                        className="h-8 text-xs"
                        type="number"
                        step="0.0001"
                        value={uomForm.factor}
                        onChange={(e) => setUomForm({ ...uomForm, factor: e.target.value })}
                      />
                    </div>
                  </div>
                  <Button
                    size="sm"
                    className="h-8 w-full text-xs"
                    disabled={!uomForm.itemId}
                    onClick={createUomAction}
                  >
                    Add conversion
                  </Button>
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Item</TableHead>
                        <TableHead>From→To</TableHead>
                        <TableHead>Factor</TableHead>
                        <TableHead />
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {uomConversions.map((u) => (
                        <TableRow key={u.id}>
                          <TableCell className="font-mono text-xs">{u.itemId}</TableCell>
                          <TableCell className="font-mono text-xs">
                            {u.fromUom}→{u.toUom}
                          </TableCell>
                          <TableCell className="text-xs">{u.factor}</TableCell>
                          <TableCell className="text-right">
                            <Button
                              size="sm"
                              variant="ghost"
                              className="h-7 text-xs text-red-600"
                              onClick={async () => {
                                await inventoryApi.deleteUomConversion(u.id);
                                await loadUomAndReasons();
                              }}
                            >
                              <Ban className="h-3 w-3" />
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))}
                      {uomConversions.length === 0 && (
                        <TableRow>
                          <TableCell colSpan={4} className="py-4 text-center text-xs text-muted-foreground">
                            No conversions yet.
                          </TableCell>
                        </TableRow>
                      )}
                    </TableBody>
                  </Table>
                </div>

                <div className="space-y-2 rounded-lg border p-4">
                  <h3 className="text-sm font-medium">Reason codes</h3>
                  <Label className="text-xs">Code</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={reasonForm.code}
                    onChange={(e) => setReasonForm({ ...reasonForm, code: e.target.value })}
                    placeholder="DAMAGED"
                  />
                  <Label className="text-xs">Label</Label>
                  <Input
                    className="h-8 text-xs"
                    value={reasonForm.label}
                    onChange={(e) => setReasonForm({ ...reasonForm, label: e.target.value })}
                  />
                  <Label className="text-xs">Movement types</Label>
                  <Input
                    className="h-8 font-mono text-xs"
                    value={reasonForm.movementTypes}
                    onChange={(e) => setReasonForm({ ...reasonForm, movementTypes: e.target.value })}
                    placeholder="ADJUST,ISSUE,RETURN"
                  />
                  <Button
                    size="sm"
                    className="h-8 w-full text-xs"
                    disabled={!reasonForm.code.trim()}
                    onClick={createReasonAction}
                  >
                    Add reason code
                  </Button>
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Code</TableHead>
                        <TableHead>Label</TableHead>
                        <TableHead>Types</TableHead>
                        <TableHead />
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {reasonCodes.map((r) => (
                        <TableRow key={r.id}>
                          <TableCell className="font-mono text-xs">{r.code}</TableCell>
                          <TableCell className="text-xs">{r.label || "—"}</TableCell>
                          <TableCell className="text-xs">{r.movementTypes || "—"}</TableCell>
                          <TableCell className="text-right">
                            <Button
                              size="sm"
                              variant="ghost"
                              className="h-7 text-xs text-red-600"
                              onClick={async () => {
                                await inventoryApi.deleteReasonCode(r.id);
                                await loadUomAndReasons();
                              }}
                            >
                              <Ban className="h-3 w-3" />
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))}
                      {reasonCodes.length === 0 && (
                        <TableRow>
                          <TableCell colSpan={4} className="py-4 text-center text-xs text-muted-foreground">
                            No reason codes yet.
                          </TableCell>
                        </TableRow>
                      )}
                    </TableBody>
                  </Table>
                </div>
              </div>
            </TabsContent>

            <TabsContent value="returns" className="space-y-4">
              <div className="grid gap-3 rounded-lg border p-4 md:grid-cols-5">
                <div>
                  <Label className="text-xs">Item</Label>
                  <Select
                    value={returnForm.itemCode}
                    onValueChange={(v) => setReturnForm({ ...returnForm, itemCode: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="SKU" />
                    </SelectTrigger>
                    <SelectContent>
                      {items.map((i) => (
                        <SelectItem key={i.id} value={i.itemCode}>
                          {i.itemCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div>
                  <Label className="text-xs">Qty</Label>
                  <Input
                    className="h-8 text-xs"
                    type="number"
                    min={1}
                    value={returnForm.quantity}
                    onChange={(e) => setReturnForm({ ...returnForm, quantity: e.target.value })}
                  />
                </div>
                <div>
                  <Label className="text-xs">Reason (optional)</Label>
                  <Input
                    className="h-8 text-xs"
                    value={returnForm.reasonCode}
                    onChange={(e) => setReturnForm({ ...returnForm, reasonCode: e.target.value })}
                    placeholder="e.g. DAMAGED"
                  />
                </div>
                <div>
                  <Label className="text-xs">Reference type</Label>
                  <Select
                    value={returnForm.referenceType}
                    onValueChange={(v) => setReturnForm({ ...returnForm, referenceType: v })}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {["PO", "DELIVERY", "MANUAL"].map((t) => (
                        <SelectItem key={t} value={t}>
                          {t}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div className="flex items-end gap-2">
                  <Input
                    className="h-8 text-xs"
                    placeholder="Ref ID (optional)"
                    value={returnForm.referenceId}
                    onChange={(e) => setReturnForm({ ...returnForm, referenceId: e.target.value })}
                  />
                  <Button
                    size="sm"
                    className="h-8 flex-1 text-xs"
                    disabled={!returnForm.itemCode}
                    onClick={submitReturn}
                  >
                    <Plus className="mr-1 h-3.5 w-3.5" /> Create
                  </Button>
                </div>
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Return #</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Reference</TableHead>
                    <TableHead>Reason</TableHead>
                    <TableHead>Created</TableHead>
                    <TableHead />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {returns.map((r) => (
                    <TableRow key={r.id}>
                      <TableCell className="font-mono text-xs">{r.returnNumber}</TableCell>
                      <TableCell className="text-xs">{r.status}</TableCell>
                      <TableCell className="text-xs">
                        {r.referenceType}
                        {r.referenceId != null ? ` #${r.referenceId}` : ""}
                      </TableCell>
                      <TableCell className="text-xs">{r.reasonCode || "—"}</TableCell>
                      <TableCell className="text-xs">
                        {r.createdAt ? new Date(r.createdAt).toLocaleString() : "—"}
                      </TableCell>
                      <TableCell className="space-x-1 text-right">
                        {r.status === "DRAFT" && (
                          <>
                            <Button
                              size="sm"
                              className="h-7 text-[11px]"
                              onClick={() => receiveReturnAction(r.id)}
                            >
                              Receive
                            </Button>
                            <Button
                              size="sm"
                              variant="outline"
                              className="h-7 text-[11px]"
                              onClick={() => cancelReturnAction(r.id)}
                            >
                              Cancel
                            </Button>
                          </>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                  {returns.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={6} className="py-8 text-center text-xs text-muted-foreground">
                        No returns yet. Create one above to start an RMA.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="approvals" className="space-y-4">
              <p className="text-sm text-muted-foreground">
                Stock adjustments that require approval before quantities are applied.
                {pendingAdjCount > 0 && (
                  <span className="ml-2 inline-flex items-center rounded-full bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800">
                    {pendingAdjCount} pending
                  </span>
                )}
              </p>

              <div className="flex items-center gap-2">
                <Select value={pendingAdjFilter} onValueChange={(v) => setPendingAdjFilter(v)}>
                  <SelectTrigger className="h-8 w-40 text-xs">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ALL">All</SelectItem>
                    <SelectItem value="PENDING">Pending</SelectItem>
                    <SelectItem value="APPROVED">Approved</SelectItem>
                    <SelectItem value="REJECTED">Rejected</SelectItem>
                  </SelectContent>
                </Select>
                <Button size="sm" className="h-8 text-xs" onClick={() => loadPendingAdjustments()}>
                  Refresh
                </Button>
              </div>

              {pendingAdjLoading ? (
                <div className="flex items-center gap-2 py-8 text-sm text-muted-foreground">
                  <Loader2 className="h-4 w-4 animate-spin" /> Loading…
                </div>
              ) : pendingAdjs.length === 0 ? (
                <p className="py-8 text-center text-sm text-muted-foreground">No adjustments found.</p>
              ) : (
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead className="text-xs">Item</TableHead>
                      <TableHead className="text-xs">Qty change</TableHead>
                      <TableHead className="text-xs">Reason</TableHead>
                      <TableHead className="text-xs">Requested by</TableHead>
                      <TableHead className="text-xs">Required approver</TableHead>
                      <TableHead className="text-xs">Status</TableHead>
                      <TableHead className="text-xs">Date</TableHead>
                      <TableHead className="text-xs text-right">Actions</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {pendingAdjs.map((adj: any) => (
                      <TableRow key={adj.id}>
                        <TableCell className="text-xs">
                          <span className="font-mono">{adj.itemCode}</span>
                          {adj.itemName && <span className="ml-1 text-muted-foreground">· {adj.itemName}</span>}
                        </TableCell>
                        <TableCell className="text-xs font-semibold">
                          <span className={adj.quantityChange > 0 ? "text-emerald-700" : "text-red-700"}>
                            {adj.quantityChange > 0 ? "+" : ""}{adj.quantityChange}
                          </span>
                        </TableCell>
                        <TableCell className="text-xs">{adj.reasonCode || "—"}</TableCell>
                        <TableCell className="text-xs">{adj.requestedByRole || "—"}</TableCell>
                        <TableCell className="text-xs font-medium">
                          {adj.requiredApproverRole || "—"}
                          {adj.approvalMode === "SEQUENTIAL" && adj.requiredMaxLevel > 1 && (
                            <span className="ml-1 text-[10px] text-muted-foreground">
                              (L{adj.currentApprovalLevel || 1}/{adj.requiredMaxLevel})
                            </span>
                          )}
                        </TableCell>
                        <TableCell className="text-xs">
                          <span className={
                            adj.status === "PENDING" ? "text-amber-700"
                              : adj.status === "APPROVED" ? "text-emerald-700"
                              : "text-red-700"
                          }>
                            {adj.status}
                          </span>
                        </TableCell>
                        <TableCell className="text-xs text-muted-foreground">
                          {adj.createdAt ? new Date(adj.createdAt).toLocaleDateString() : "—"}
                        </TableCell>
                        <TableCell className="text-right">
                          {adj.status === "PENDING" && (
                            <div className="flex items-center justify-end gap-1">
                              <Button
                                size="sm"
                                className="h-7 text-[11px] bg-emerald-600 hover:bg-emerald-700"
                                onClick={async () => {
                                  try {
                                    await inventoryApi.resolveAdjustment(adj.id, "APPROVED");
                                    toast({ title: "Approved", description: `Adjustment for ${adj.itemCode} applied.` });
                                    await loadPendingAdjustments();
                                  } catch (e) {
                                    toast({ title: "Error", description: e instanceof Error ? e.message : "Failed", variant: "destructive" });
                                  }
                                }}
                              >
                                Approve
                              </Button>
                              <Button
                                size="sm"
                                variant="outline"
                                className="h-7 text-[11px] border-red-200 text-red-600 hover:bg-red-50"
                                onClick={async () => {
                                  const reason = prompt("Rejection reason (optional):");
                                  try {
                                    await inventoryApi.resolveAdjustment(adj.id, "REJECTED", reason || undefined);
                                    toast({ title: "Rejected", description: `Adjustment for ${adj.itemCode} rejected.` });
                                    await loadPendingAdjustments();
                                  } catch (e) {
                                    toast({ title: "Error", description: e instanceof Error ? e.message : "Failed", variant: "destructive" });
                                  }
                                }}
                              >
                                Reject
                              </Button>
                            </div>
                          )}
                          {adj.status === "REJECTED" && adj.rejectionReason && (
                            <span className="text-[10px] text-muted-foreground" title={adj.rejectionReason}>
                              {adj.rejectionReason.length > 30
                                ? adj.rejectionReason.slice(0, 30) + "…"
                                : adj.rejectionReason}
                            </span>
                          )}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              )}
            </TabsContent>

            <TabsContent value="outbox" className="space-y-4">
              <p className="text-sm text-muted-foreground">
                Kafka outbox events from inventory — retry FAILED rows after fixing downstream issues.
              </p>
              <div className="grid gap-3 sm:grid-cols-3">
                {(["PENDING", "SENT", "FAILED"] as const).map((s) => (
                  <div key={s} className="rounded-lg border p-3 text-center">
                    <div className="text-xs uppercase text-muted-foreground">{s}</div>
                    <div className="text-2xl font-semibold tabular-nums">
                      {outboxCounts[s] ?? 0}
                    </div>
                  </div>
                ))}
              </div>
              <div className="flex flex-wrap items-end gap-2">
                <div>
                  <Label className="text-xs">Status filter</Label>
                  <Select
                    value={outboxStatusFilter}
                    onValueChange={(v) => setOutboxStatusFilter(v)}
                  >
                    <SelectTrigger className="h-8 w-[140px] text-xs">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="FAILED">FAILED</SelectItem>
                      <SelectItem value="PENDING">PENDING</SelectItem>
                      <SelectItem value="SENT">SENT</SelectItem>
                    </SelectContent>
                  </Select>
                </div>
                <Button size="sm" className="h-8 text-xs" onClick={() => loadOutbox()}>
                  Refresh
                </Button>
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>ID</TableHead>
                    <TableHead>Topic</TableHead>
                    <TableHead>Key</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead>Attempts</TableHead>
                    <TableHead>Created</TableHead>
                    <TableHead>Error</TableHead>
                    <TableHead />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {outboxEvents.map((ev) => (
                    <TableRow key={ev.id}>
                      <TableCell className="font-mono text-xs">{ev.id}</TableCell>
                      <TableCell className="text-xs">{ev.topic}</TableCell>
                      <TableCell className="max-w-[120px] truncate font-mono text-xs">
                        {ev.messageKey || "—"}
                      </TableCell>
                      <TableCell className="text-xs">{ev.status}</TableCell>
                      <TableCell className="text-xs">{ev.attempts ?? 0}</TableCell>
                      <TableCell className="text-xs">
                        {ev.createdAt ? new Date(ev.createdAt).toLocaleString() : "—"}
                      </TableCell>
                      <TableCell className="max-w-[200px] truncate text-xs text-muted-foreground">
                        {ev.lastError || "—"}
                      </TableCell>
                      <TableCell className="text-right">
                        {(ev.status === "FAILED" || ev.status === "PENDING") && (
                          <Button
                            size="sm"
                            variant="outline"
                            className="h-7 text-[11px]"
                            onClick={() => retryOutboxEvent(ev.id)}
                          >
                            Retry
                          </Button>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                  {outboxEvents.length === 0 && (
                    <TableRow>
                      <TableCell
                        colSpan={8}
                        className="py-8 text-center text-xs text-muted-foreground"
                      >
                        No {outboxStatusFilter} outbox events.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </TabsContent>

            {moduleOn(config, "WAREHOUSE") && (
              <TabsContent value="rf-hu" className="space-y-4">
                <div className="grid gap-4 lg:grid-cols-2">
                  <div className="space-y-3 rounded-lg border p-4">
                    <h3 className="text-sm font-medium">RF scanner workflow</h3>
                    <p className="text-xs text-muted-foreground">
                      Scan location → item, or use pack/task mode for guided pack confirm.
                    </p>
                    <Label className="text-xs">Location code</Label>
                    <Input
                      className="h-8 font-mono text-xs"
                      placeholder="MAIN"
                      value={rfForm.locationCode}
                      onChange={(e) => setRfForm({ ...rfForm, locationCode: e.target.value })}
                    />
                    <Label className="text-xs">Item / barcode</Label>
                    <Input
                      className="h-8 font-mono text-xs"
                      placeholder="SKU or barcode"
                      value={rfForm.barcode || rfForm.itemCode}
                      onChange={(e) =>
                        setRfForm({ ...rfForm, barcode: e.target.value, itemCode: e.target.value })
                      }
                      onKeyDown={(e) => e.key === "Enter" && runRfScan()}
                    />
                    <div className="grid grid-cols-3 gap-2">
                      <div>
                        <Label className="text-xs">Qty</Label>
                        <Input
                          className="h-8 text-xs"
                          type="number"
                          min={1}
                          value={rfForm.quantity}
                          onChange={(e) => setRfForm({ ...rfForm, quantity: e.target.value })}
                        />
                      </div>
                      <div>
                        <Label className="text-xs">Pack ID</Label>
                        <Input
                          className="h-8 text-xs"
                          placeholder="optional"
                          value={rfForm.packId}
                          onChange={(e) => setRfForm({ ...rfForm, packId: e.target.value })}
                        />
                      </div>
                      <div>
                        <Label className="text-xs">Task ID</Label>
                        <Input
                          className="h-8 text-xs"
                          placeholder="optional"
                          value={rfForm.taskId}
                          onChange={(e) => setRfForm({ ...rfForm, taskId: e.target.value })}
                        />
                      </div>
                    </div>
                    <Button size="sm" className="h-8 text-xs" onClick={runRfScan}>
                      <ScanLine className="mr-1 h-3.5 w-3.5" /> Submit scan
                    </Button>
                    {rfResult && (
                      <div className="rounded-md bg-muted/50 p-3 text-xs">
                        <div className="font-medium">{rfResult.step}</div>
                        <div className="text-muted-foreground">{rfResult.message}</div>
                        {rfResult.complete != null && (
                          <div className="mt-1">Complete: {String(rfResult.complete)}</div>
                        )}
                        {(rfResult.nextHints || []).length > 0 && (
                          <ul className="mt-2 list-inside list-disc">
                            {rfResult.nextHints.map((h: any, i: number) => (
                              <li key={i}>{h.hint || JSON.stringify(h)}</li>
                            ))}
                          </ul>
                        )}
                      </div>
                    )}
                  </div>

                  <div className="space-y-3 rounded-lg border p-4">
                    <h3 className="text-sm font-medium">Handling units</h3>
                    <Label className="text-xs">HU code</Label>
                    <Input
                      className="h-8 font-mono text-xs"
                      placeholder="LPN-001"
                      value={huForm.huCode}
                      onChange={(e) => setHuForm({ ...huForm, huCode: e.target.value })}
                    />
                    <div className="grid grid-cols-2 gap-2">
                      <div>
                        <Label className="text-xs">Type</Label>
                        <Select
                          value={huForm.type}
                          onValueChange={(v) => setHuForm({ ...huForm, type: v })}
                        >
                          <SelectTrigger className="h-8 text-xs">
                            <SelectValue />
                          </SelectTrigger>
                          <SelectContent>
                            {["TOTE", "CARTON", "PALLET", "LPN"].map((t) => (
                              <SelectItem key={t} value={t}>
                                {t}
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>
                      <div>
                        <Label className="text-xs">Location</Label>
                        <Select
                          value={huForm.locationId || "__none__"}
                          onValueChange={(v) =>
                            setHuForm({ ...huForm, locationId: v === "__none__" ? "" : v })
                          }
                        >
                          <SelectTrigger className="h-8 text-xs">
                            <SelectValue placeholder="Optional" />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="__none__">—</SelectItem>
                            {locations.filter((l) => l.active).map((l) => (
                              <SelectItem key={l.id} value={String(l.id)}>
                                {l.code}
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>
                    </div>
                    <div className="grid grid-cols-2 gap-2">
                      <div>
                        <Label className="text-xs">Pack order ID</Label>
                        <Select
                          value={huForm.packOrderId || "__none__"}
                          onValueChange={(v) =>
                            setHuForm({ ...huForm, packOrderId: v === "__none__" ? "" : v })
                          }
                        >
                          <SelectTrigger className="h-8 text-xs">
                            <SelectValue placeholder="Optional" />
                          </SelectTrigger>
                          <SelectContent>
                            <SelectItem value="__none__">—</SelectItem>
                            {packs.map((p) => (
                              <SelectItem key={p.id} value={String(p.id)}>
                                {p.packNumber || p.id} ({p.status})
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </div>
                      <div>
                        <Label className="text-xs">Carrier</Label>
                        <Input
                          className="h-8 text-xs"
                          value={huForm.carrierCode}
                          onChange={(e) =>
                            setHuForm({ ...huForm, carrierCode: e.target.value })
                          }
                        />
                      </div>
                    </div>
                    <Label className="text-xs">Tracking #</Label>
                    <Input
                      className="h-8 text-xs"
                      value={huForm.trackingNumber}
                      onChange={(e) =>
                        setHuForm({ ...huForm, trackingNumber: e.target.value })
                      }
                    />
                    <Button
                      size="sm"
                      className="h-8 text-xs"
                      disabled={!huForm.huCode.trim()}
                      onClick={createHandlingUnit}
                    >
                      <Plus className="mr-1 h-3.5 w-3.5" /> Create HU
                    </Button>
                  </div>
                </div>
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Code</TableHead>
                      <TableHead>Type</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead>Pack</TableHead>
                      <TableHead>Carrier</TableHead>
                      <TableHead>Tracking</TableHead>
                      <TableHead />
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {handlingUnits.map((hu) => (
                      <TableRow key={hu.id}>
                        <TableCell className="font-mono text-xs">{hu.huCode}</TableCell>
                        <TableCell className="text-xs">{hu.type}</TableCell>
                        <TableCell className="text-xs">{hu.status}</TableCell>
                        <TableCell className="text-xs">{hu.packOrderId ?? "—"}</TableCell>
                        <TableCell className="text-xs">{hu.carrierCode || "—"}</TableCell>
                        <TableCell className="text-xs">{hu.trackingNumber || "—"}</TableCell>
                        <TableCell className="text-right">
                          {!hu.packOrderId &&
                            packs
                              .filter((p) => p.status === "PACKED" || p.status === "OPEN")
                              .slice(0, 3)
                              .map((p) => (
                                <Button
                                  key={p.id}
                                  size="sm"
                                  variant="outline"
                                  className="mr-1 h-7 text-[11px]"
                                  onClick={() => attachHuAction(hu.id, p.id)}
                                >
                                  → {p.packNumber || `#${p.id}`}
                                </Button>
                              ))}
                        </TableCell>
                      </TableRow>
                    ))}
                    {handlingUnits.length === 0 && (
                      <TableRow>
                        <TableCell
                          colSpan={7}
                          className="py-8 text-center text-xs text-muted-foreground"
                        >
                          No handling units. Create cartons/totes for pack &amp; ship.
                        </TableCell>
                      </TableRow>
                    )}
                  </TableBody>
                </Table>
              </TabsContent>
            )}

            <TabsContent value="config" className="space-y-4">
              {config && (
                <div className="max-w-2xl space-y-4 rounded-lg border p-4">
                  <div className="grid gap-3 md:grid-cols-2">
                    <div>
                      <Label className="text-xs">Profile</Label>
                      <Select
                        value={config.profileCode || "GENERAL"}
                        onValueChange={(v) => setConfig({ ...config, profileCode: v })}
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          {["GENERAL", "RETAIL", "MANUFACTURING", "HEALTHCARE", "CONSTRUCTION", "SERVICES"].map(
                            (p) => (
                              <SelectItem key={p} value={p}>
                                {p}
                              </SelectItem>
                            )
                          )}
                        </SelectContent>
                      </Select>
                    </div>
                    <div>
                      <Label className="text-xs">Valuation method</Label>
                      <Select
                        value={config.valuationMethod || "AVERAGE"}
                        onValueChange={(v) => setConfig({ ...config, valuationMethod: v })}
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="AVERAGE">AVERAGE</SelectItem>
                          <SelectItem value="FIFO">FIFO</SelectItem>
                        </SelectContent>
                      </Select>
                    </div>
                    <div>
                      <Label className="text-xs">Low-stock strategy</Label>
                      <Select
                        value={config.lowStockStrategy || "MIN_MAX"}
                        onValueChange={(v) => setConfig({ ...config, lowStockStrategy: v })}
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="MIN_MAX">Min / Max</SelectItem>
                          <SelectItem value="REORDER_POINT">Reorder point</SelectItem>
                        </SelectContent>
                      </Select>
                    </div>
                    <div>
                      <Label className="text-xs">Default location</Label>
                      <Select
                        value={
                          config.defaultLocationId
                            ? String(config.defaultLocationId)
                            : "__none__"
                        }
                        onValueChange={(v) =>
                          setConfig({
                            ...config,
                            defaultLocationId: v === "__none__" ? null : Number(v),
                          })
                        }
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue placeholder="Select location" />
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
                  </div>

                  <div>
                    <Label className="text-xs">Enabled modules</Label>
                    <p className="mb-2 text-[11px] text-muted-foreground">
                      Turn features on/off for this tenant. Column layouts are saved separately via
                      the Columns control on each table.
                    </p>
                    <div className="grid gap-2 sm:grid-cols-2">
                      {INVENTORY_MODULES.map((m) => {
                        const on = (config.enabledModules || []).includes(m.key);
                        return (
                          <label
                            key={m.key}
                            className="flex items-center gap-2 rounded border px-2 py-1.5 text-sm"
                          >
                            <input
                              type="checkbox"
                              checked={on}
                              onChange={(e) => toggleModule(m.key, e.target.checked)}
                            />
                            {m.label}
                          </label>
                        );
                      })}
                    </div>
                  </div>

                  <label className="flex items-center gap-2 text-sm">
                    <input
                      type="checkbox"
                      checked={config.trackPurchaseSupplyOnPoApproval !== false}
                      onChange={(e) =>
                        setConfig({
                          ...config,
                          trackPurchaseSupplyOnPoApproval: e.target.checked,
                        })
                      }
                    />
                    Track PO as on-order supply (recommended — does not reduce available)
                  </label>
                  <label className="flex items-center gap-2 text-sm">
                    <input
                      type="checkbox"
                      checked={!!config.autoReserveOnPoApproval}
                      onChange={(e) =>
                        setConfig({ ...config, autoReserveOnPoApproval: e.target.checked })
                      }
                    />
                    Legacy: auto-reserve on-hand on PO approval (reduces available)
                  </label>
                  <label className="flex items-center gap-2 text-sm">
                    <input
                      type="checkbox"
                      checked={!!config.autoReceiveOnDelivery}
                      onChange={(e) =>
                        setConfig({ ...config, autoReceiveOnDelivery: e.target.checked })
                      }
                    />
                    Auto-receive on delivery
                  </label>
                  <label className="flex items-center gap-2 text-sm">
                    <input
                      type="checkbox"
                      checked={!!config.allowNegativeStock}
                      onChange={(e) =>
                        setConfig({ ...config, allowNegativeStock: e.target.checked })
                      }
                    />
                    Allow negative stock
                  </label>
                  <Button size="sm" className="text-xs" onClick={saveConfig}>
                    Save config
                  </Button>
                </div>
              )}
            </TabsContent>

            <TabsContent value="valuation" className="space-y-4">
              <div className="flex items-center justify-between gap-2">
                <p className="text-sm text-muted-foreground">
                  Method: <strong>{valuation?.valuationMethod || "—"}</strong>
                  {" · "}
                  Total:{" "}
                  <strong>
                    {valuation?.totalInventoryValue != null
                      ? Number(valuation.totalInventoryValue).toLocaleString(undefined, {
                          style: "currency",
                          currency: "USD",
                        })
                      : "—"}
                  </strong>
                </p>
                <div className="flex gap-2">
                  <ColumnCustomizer
                    defs={valCols.defs}
                    prefs={valCols.prefs}
                    onToggle={valCols.setVisible}
                    onReorder={valCols.reorder}
                    onReset={valCols.reset}
                  />
                  <Button size="sm" variant="outline" className="h-8 text-xs" onClick={loadValuation}>
                    Refresh
                  </Button>
                </div>
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    {valCols.columns.map((c) => (
                      <TableHead key={c.id}>{c.label}</TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {(valuation?.lines || []).map((line: any) => (
                    <TableRow key={line.itemId}>
                      {valCols.columns.map((c) => {
                        if (c.id === "sku")
                          return (
                            <TableCell key={c.id} className="font-mono text-xs">
                              {line.itemCode}
                            </TableCell>
                          );
                        if (c.id === "name")
                          return <TableCell key={c.id}>{line.name}</TableCell>;
                        if (c.id === "qty")
                          return <TableCell key={c.id}>{line.quantityOnHand}</TableCell>;
                        if (c.id === "unitCost")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {Number(line.unitCost || 0).toFixed(4)}
                            </TableCell>
                          );
                        if (c.id === "value")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {Number(line.extendedValue || 0).toFixed(2)}
                            </TableCell>
                          );
                        if (c.id === "basis")
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {line.costingBasis}
                            </TableCell>
                          );
                        return null;
                      })}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TabsContent>

            <TabsContent value="reports" className="space-y-4">
              <div className="flex flex-wrap items-center gap-2">
                {(["reorder", "aging", "abc", "dead-stock"] as const).map((t) => (
                  <Button
                    key={t}
                    size="sm"
                    variant={reportType === t ? "default" : "outline"}
                    className="h-8 text-xs capitalize"
                    onClick={() => loadReport(t)}
                  >
                    {t.replace("-", " ")}
                  </Button>
                ))}
                <Button
                  size="sm"
                  variant="secondary"
                  className="h-8 text-xs"
                  disabled={replenishBusy}
                  onClick={generateReplenishment}
                >
                  {replenishBusy ? (
                    <Loader2 className="mr-1 h-3.5 w-3.5 animate-spin" />
                  ) : null}
                  Generate replenishment
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  className="h-8 text-xs"
                  onClick={loadReplenishment}
                >
                  Open suggestions
                </Button>
              </div>
              {replenishment.length > 0 && (
                <div className="space-y-2 rounded-lg border p-3">
                  <h3 className="text-sm font-medium">Replenishment review queue</h3>
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>SKU</TableHead>
                        <TableHead>Avail</TableHead>
                        <TableHead>On order</TableHead>
                        <TableHead>Projected</TableHead>
                        <TableHead>Suggest</TableHead>
                        <TableHead>Status</TableHead>
                        <TableHead>PR</TableHead>
                        <TableHead></TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {replenishment.map((s) => (
                        <TableRow key={s.id}>
                          <TableCell className="font-mono text-xs">{s.itemCode}</TableCell>
                          <TableCell className="text-xs">{s.available}</TableCell>
                          <TableCell className="text-xs">{s.onOrder}</TableCell>
                          <TableCell className="text-xs">{s.projectedAvailable}</TableCell>
                          <TableCell className="text-xs font-medium">{s.suggestedQty}</TableCell>
                          <TableCell className="text-xs">{s.status}</TableCell>
                          <TableCell className="font-mono text-xs">
                            {s.requisitionId ?? "—"}
                          </TableCell>
                          <TableCell className="space-x-1">
                            {(s.status === "OPEN" || s.status === "APPROVED") && (
                              <>
                                {s.status === "OPEN" && (
                                  <Button
                                    size="sm"
                                    variant="outline"
                                    className="h-7 text-xs"
                                    onClick={() => approveReplenishmentOnly(s)}
                                  >
                                    Approve
                                  </Button>
                                )}
                                <Button
                                  size="sm"
                                  className="h-7 text-xs"
                                  onClick={() => approveReplenishmentCreatePr(s)}
                                >
                                  Create PR
                                </Button>
                                <Button
                                  size="sm"
                                  variant="ghost"
                                  className="h-7 text-xs"
                                  onClick={async () => {
                                    try {
                                      await inventoryApi.dismissReplenishment(s.id);
                                      await loadReplenishment();
                                    } catch (e) {
                                      toast({
                                        title: "Dismiss failed",
                                        description: e instanceof Error ? e.message : "Error",
                                        variant: "destructive",
                                      });
                                    }
                                  }}
                                >
                                  Dismiss
                                </Button>
                              </>
                            )}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>
              )}
              {reportLoading && (
                <div className="flex items-center gap-2 py-4 text-sm text-muted-foreground">
                  <Loader2 className="h-4 w-4 animate-spin" /> Loading…
                </div>
              )}
              {reportData && (
                <Table>
                  <TableHeader>
                    <TableRow>
                      {(REPORT_COLUMNS[reportType] || []).map((c) => (
                        <TableHead key={c.id}>{c.label}</TableHead>
                      ))}
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {(reportData.lines || []).map((line: any, idx: number) => (
                      <TableRow key={line.itemId ?? idx}>
                        {(REPORT_COLUMNS[reportType] || []).map((c) => {
                          if (c.id === "sku")
                            return (
                              <TableCell key={c.id} className="font-mono text-xs">
                                {line.itemCode}
                              </TableCell>
                            );
                          if (c.id === "valueShare")
                            return (
                              <TableCell key={c.id} className="text-xs">
                                {line.valueShare != null
                                  ? `${(Number(line.valueShare) * 100).toFixed(1)}%`
                                  : "—"}
                              </TableCell>
                            );
                          return (
                            <TableCell key={c.id} className="text-xs">
                              {line[c.id] ?? "—"}
                            </TableCell>
                          );
                        })}
                      </TableRow>
                    ))}
                    {(reportData.lines || []).length === 0 && (
                      <TableRow>
                        <TableCell
                          colSpan={(REPORT_COLUMNS[reportType] || []).length}
                          className="py-8 text-center text-xs text-muted-foreground"
                        >
                          No data for this report.
                        </TableCell>
                      </TableRow>
                    )}
                  </TableBody>
                </Table>
              )}
              {!reportData && !reportLoading && (
                <p className="text-sm text-muted-foreground">
                  Select a report above to load it.
                </p>
              )}
            </TabsContent>
          </Tabs>
        </div>
      </DashboardLayout>
    </RequireAccess>
  );
}
