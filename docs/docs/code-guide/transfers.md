# Transfers and requisitions

ADR-025. Module `inventory` (`api` / `internal`). Stock only ever moves through `StockService.transfer`
(TRANSFER_OUT / TRANSFER_IN at the batch's cost), so the same batch travels end to end.

## The acting location
Every route is `/api/v1/inventory/locations/{locationId}/…`, where `{locationId}` is **where the user acts**:
the source drafts, posts and dispatches; the destination receives and resolves discrepancies; the requester raises
and cancels requisitions; the supplier fills them. Access checks the right permission **at that location**:
`inventory.transfer` (move), `inventory.adjust` (discrepancies), `inventory.requisition` (request), `inventory.read`.

## Transfers
- **Within a branch** (`IN_BRANCH`): draft → **post** (everything moves at once; `STOCK_TRANSFER` number).
- **Between branches** (`BETWEEN_BRANCHES`, same company only): draft → **dispatch** (source → the sending branch's
  active `IN_TRANSIT` location; numbered here) → **receive** at the destination by someone other than the dispatcher.
  The receiver enters what arrived per line: `TransferMath.arrival` moves min(sent, received) out of transit.
- Every multi-line move takes `lockProducts` (id order) first; documents lock with FORCE_INCREMENT (`version + 1`).

## Discrepancies (two people)
SHORT → `FOUND` (transit → destination) or `WRITTEN_OFF` (ADJUSTMENT_OUT from transit).
EXCESS → `ACCEPTED` (ADJUSTMENT_IN into the same batch at the destination, via `returnInto`) or `REJECTED` (nothing).
One person proposes, another confirms (service check + `ck_transfer_discrepancy_two_people`). Stock moves on confirm.

## Requisitions
Requested in packs, one line per product. **Fill** (at the supplier) plans FEFO for everything outstanding and creates
one transfer draft linked to the request (`stock_requisition_id`, line links). Status (OPEN / PARTIAL / FILLED)
follows what non-cancelled transfers carry; `RequisitionStatusRefresher` recomputes it after a fill and after a
carrying transfer is cancelled. Cancel only while nothing was sent.

## Peer locations
`GET …/peer-locations`: the company's other active locations (destinations / suppliers). Needed because
`GET /inventory/locations` only lists places the user can read.

## Dev setup (one time per company / branch)
- Numbering: `STOCK_TRANSFER` (e.g. `TR-{FY_SHORT}-{SEQ}`) and `STOCK_REQUISITION` (`RQ-{FY_SHORT}-{SEQ}`).
- Each branch that sends to other branches: an active **In-transit** location, or dispatch fails with
  `TRANSIT_LOCATION_MISSING`.
- A second user per branch: receiving and confirming discrepancies must be someone else.

## Gotchas
- Text blocks strip trailing spaces: never end one with `WHERE ` and concatenate after it (standards).
- Quantities on transfers are **base units**; requisitions are asked in **packs**.