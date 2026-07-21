"use client";

import { Columns3, ChevronUp, ChevronDown, RotateCcw } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import type { TableColumnDef } from "@/lib/inventory-table-columns";

type Props = {
  defs: TableColumnDef[];
  prefs: { visible: string[]; order: string[] };
  onToggle: (columnId: string, visible: boolean) => void;
  onReorder: (columnId: string, direction: "up" | "down") => void;
  onReset: () => void;
};

export function ColumnCustomizer({ defs, prefs, onToggle, onReorder, onReset }: Props) {
  const visibleSet = new Set(prefs.visible);
  const orderedDefs = prefs.order
    .map((id) => defs.find((d) => d.id === id))
    .filter(Boolean) as TableColumnDef[];
  // Include any defs missing from order
  for (const d of defs) {
    if (!orderedDefs.find((x) => x.id === d.id)) orderedDefs.push(d);
  }

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="outline" size="sm" className="h-8 gap-1.5 text-xs">
          <Columns3 className="h-3.5 w-3.5" />
          Columns
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-72 p-2">
        <DropdownMenuLabel className="flex items-center justify-between px-1 py-1 text-xs font-medium">
          Show / hide columns
          <Button
            variant="ghost"
            size="sm"
            className="h-6 px-1.5 text-[10px]"
            onClick={(e) => {
              e.preventDefault();
              onReset();
            }}
          >
            <RotateCcw className="mr-1 h-3 w-3" /> Reset
          </Button>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        <div className="max-h-72 space-y-0.5 overflow-y-auto">
          {orderedDefs.map((col, idx) => {
            const checked = visibleSet.has(col.id) || !!col.required;
            return (
              <div
                key={col.id}
                className="flex items-center gap-2 rounded px-1 py-1.5 hover:bg-muted/60"
                onClick={(e) => e.preventDefault()}
              >
                <Checkbox
                  id={`col-${col.id}`}
                  checked={checked}
                  disabled={!!col.required}
                  onCheckedChange={(v) => onToggle(col.id, v === true)}
                />
                <label
                  htmlFor={`col-${col.id}`}
                  className="flex-1 cursor-pointer text-xs leading-none"
                >
                  {col.label}
                  {col.required ? (
                    <span className="ml-1 text-[10px] text-muted-foreground">(required)</span>
                  ) : null}
                </label>
                <div className="flex gap-0.5">
                  <Button
                    variant="ghost"
                    size="sm"
                    className="h-6 w-6 p-0"
                    disabled={idx === 0}
                    onClick={() => onReorder(col.id, "up")}
                  >
                    <ChevronUp className="h-3 w-3" />
                  </Button>
                  <Button
                    variant="ghost"
                    size="sm"
                    className="h-6 w-6 p-0"
                    disabled={idx === orderedDefs.length - 1}
                    onClick={() => onReorder(col.id, "down")}
                  >
                    <ChevronDown className="h-3 w-3" />
                  </Button>
                </div>
              </div>
            );
          })}
        </div>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
