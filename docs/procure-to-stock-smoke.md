# Procure-to-stock smoke checklist

Use after deploying inventory, procurement, delivery, and frontend.

## 1. PO → on-order supply
1. Approve a PO with line item codes that exist in inventory.
2. Ops → **On order**: lines appear with remaining qty.
3. Re-publish the same `po.approved` (or restart consumer) — supply must **not** double (inbox).

## 2. Receive against supply + ATP
1. Warehouse receive with **Against on-order** selected.
2. Catalog shows **On order** down, **Projected** updated.
3. Quarantine checkbox: lot status `QUARANTINE`; pick/issue blocked until Release.

## 3. Replenishment → PR → PO link
1. Reports → Generate replenishment.
2. **Create PR** — requisition created, submitted, suggestion `ORDERED` with `requisitionId`.
3. After PO approved from that requisition, suggestion gains `poId`.

## 4. WMS wave → pack → ship
1. Set location **aisle / bay / pickSequence** on bins.
2. Create multi-line wave → **Execute** (pick path ordered by sequence).
3. Optional: **Create tasks** from wave → Assign / Start / Complete (or RF scan).
4. **Pack** from completed wave → confirm lines (qty can be partial until full).
5. Create HU, attach to pack, **Ship** with carrier + tracking (wave packs do not double-issue stock).

## 5. RF scan
1. `POST /inventory/warehouse/rf/scan` with `locationCode` then item barcode.
2. Pack mode: `{ packId, barcode, quantity }` until `PACK_COMPLETE`.

## 6. Outbox observability
1. `GET /inventory/outbox/counts` — PENDING / SENT / FAILED.
2. `GET /inventory/outbox?status=FAILED` — retry via `POST /inventory/outbox/{id}/retry`.
3. Procurement/delivery outbox tables back `po.approved` / `delivery.completed`.

## 7. Attributes
1. Define ITEM SELECT with options; LOCATION attrs via `/locations/{id}/attributes`.
2. Set `visibleToRoles`, `minValue`/`maxValue`/`pattern` — invalid values rejected.
