"use client";

import { Button } from "@/components/ui/button";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import { formatMoney } from "@/lib/format";
import { StatusChip } from "@/components/status-chip";

export function OnOrderPanel({
  lines,
  onRefresh,
  onReceive,
}: {
  lines: any[];
  onRefresh: () => void;
  onReceive: (line: any) => void;
}) {
  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <p className="text-xs text-muted-foreground">
          Expected inbound from approved POs. Does not reduce available stock until received.
        </p>
        <Button size="sm" variant="outline" className="h-8 text-xs" onClick={onRefresh}>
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
          {lines.map((l) => (
            <TableRow key={l.id}>
              <TableCell className="font-mono text-xs">#{l.poId}</TableCell>
              <TableCell className="font-mono text-xs">{l.itemCode}</TableCell>
              <TableCell className="text-xs">{l.qtyOrdered}</TableCell>
              <TableCell className="text-xs">{l.qtyReceived}</TableCell>
              <TableCell className="text-xs font-medium">{l.qtyRemaining}</TableCell>
              <TableCell className="text-xs">
                {l.unitCost != null ? formatMoney(l.unitCost) : "—"}
              </TableCell>
              <TableCell className="text-xs">
                <StatusChip status={l.status} />
              </TableCell>
              <TableCell>
                <Button
                  size="sm"
                  variant="outline"
                  className="h-7 text-xs"
                  onClick={() => onReceive(l)}
                >
                  Receive
                </Button>
              </TableCell>
            </TableRow>
          ))}
          {lines.length === 0 && (
            <TableRow>
              <TableCell colSpan={8} className="py-8 text-center text-xs text-muted-foreground">
                No open purchase supply. Approve a PO with item codes to populate on-order.
              </TableCell>
            </TableRow>
          )}
        </TableBody>
      </Table>
    </div>
  );
}
