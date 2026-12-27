"use client";

import { Button } from "@/components/ui/button";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import { ColumnCustomizer } from "@/components/column-customizer";
import { formatMoney } from "@/lib/format";

type ColApi = {
  defs: any[];
  prefs: any;
  columns: { id: string; label: string }[];
  setVisible: (...args: any[]) => void;
  reorder: (...args: any[]) => void;
  reset: () => void;
};

export function ValuationPanel({
  valuation,
  valCols,
  onRefresh,
}: {
  valuation: any;
  valCols: ColApi;
  onRefresh: () => void;
}) {
  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <p className="text-sm text-muted-foreground">
          Method: <strong>{valuation?.valuationMethod || "—"}</strong>
          {" · "}
          Total:{" "}
          <strong>
            {valuation?.totalInventoryValue != null
              ? formatMoney(valuation.totalInventoryValue)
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
          <Button size="sm" variant="outline" className="h-8 text-xs" onClick={onRefresh}>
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
                      {formatMoney(line.extendedValue || 0)}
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
    </div>
  );
}
