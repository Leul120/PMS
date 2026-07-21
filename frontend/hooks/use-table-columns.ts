"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { inventoryApi } from "@/lib/api";
import {
  TableColumnDef,
  TableColumnPrefs,
  defaultPrefs,
  resolveColumns,
  toggleColumnVisible,
  moveColumn,
} from "@/lib/inventory-table-columns";

type TablesMap = Record<string, TableColumnPrefs>;

function readLocal(tableId: string): TableColumnPrefs | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = localStorage.getItem(`inv-table-cols:${tableId}`);
    return raw ? (JSON.parse(raw) as TableColumnPrefs) : null;
  } catch {
    return null;
  }
}

function writeLocal(tableId: string, prefs: TableColumnPrefs) {
  if (typeof window === "undefined") return;
  localStorage.setItem(`inv-table-cols:${tableId}`, JSON.stringify(prefs));
}

/**
 * Column visibility/order for inventory tables.
 * Local-first for snappy UX; syncs into tenant inventory config.uiPreferences when possible.
 */
export function useTableColumns(tableId: string, defs: TableColumnDef[]) {
  const defaults = useMemo(() => defaultPrefs(defs), [defs]);
  const [prefs, setPrefs] = useState<TableColumnPrefs>(defaults);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let cancelled = false;
    const local = readLocal(tableId);
    if (local) setPrefs(local);

    (async () => {
      try {
        const config = await inventoryApi.getConfig();
        const tables = (config?.uiPreferences?.tables || {}) as TablesMap;
        const remote = tables[tableId];
        if (!cancelled && remote?.visible?.length) {
          setPrefs(remote);
          writeLocal(tableId, remote);
        }
      } catch {
        // offline / unauthorized — keep local defaults
      } finally {
        if (!cancelled) setReady(true);
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [tableId]);

  const persist = useCallback(
    async (next: TableColumnPrefs) => {
      setPrefs(next);
      writeLocal(tableId, next);
      try {
        const config = await inventoryApi.getConfig();
        const tables = { ...(config?.uiPreferences?.tables || {}) } as TablesMap;
        tables[tableId] = next;
        await inventoryApi.updateConfig({
          uiPreferences: {
            ...(config?.uiPreferences || {}),
            tables,
          },
        });
      } catch {
        // local prefs still applied
      }
    },
    [tableId]
  );

  const columns = useMemo(() => resolveColumns(defs, prefs), [defs, prefs]);

  const setVisible = useCallback(
    (columnId: string, visible: boolean) => {
      void persist(toggleColumnVisible(defs, prefs, columnId, visible));
    },
    [defs, prefs, persist]
  );

  const reorder = useCallback(
    (columnId: string, direction: "up" | "down") => {
      void persist(moveColumn(prefs, columnId, direction));
    },
    [prefs, persist]
  );

  const reset = useCallback(() => {
    void persist(defaultPrefs(defs));
  }, [defs, persist]);

  const isVisible = useCallback(
    (columnId: string) => columns.some((c) => c.id === columnId),
    [columns]
  );

  return {
    columns,
    prefs,
    defs,
    ready,
    isVisible,
    setVisible,
    reorder,
    reset,
    colSpan: columns.length || 1,
  };
}
