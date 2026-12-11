# ADR-025: Stock transfers and requisitions

Status: Proposed (Step 13) · Builds on ADR-021 (stock), ADR-016 (two people), ADR-024 (quarantine by location)

## Context
Stock moves inside a branch (shelf ↔ store ↔ quarantine) and between branches of one company. Moving between
branches takes time and things go missing; branches also need to ask for stock before someone sends it.

## Decisions
- **T1 Within a branch: instant.** One document, lines are batches; posting moves every line at once with
  `StockService.transfer` (TRANSFER_OUT / TRANSFER_IN, batch cost). Number `STOCK_TRANSFER` at posting.
- **T2 Between branches (same company only): draft → dispatched → received.** Dispatch moves each line from the
  source to the **sending branch's IN_TRANSIT location** (none → refused); receipt moves what arrived from in-transit to
  the destination. The same batch moves end to end, at its cost — no margin, no invoice. A different company is a sale
  (distribution, later). Number `STOCK_TRANSFER` at dispatch.
- **T3 Receiving actual quantities.** The receiver enters, per line, what arrived. Less than sent → the shortfall stays
  in transit as a **SHORT** discrepancy. More than sent → nothing extra moves; an **EXCESS** discrepancy is recorded.
- **T4 Resolving discrepancies takes two people** (`inventory.adjust`, ADR-021 rule): one proposes, another confirms.
  SHORT → `FOUND` (transfer in-transit → destination) or `WRITTEN_OFF` (ADJUSTMENT_OUT from in-transit).
  EXCESS → `ACCEPTED` (ADJUSTMENT_IN at the destination, same batch) or `REJECTED` (nothing moves; goods go back on a
  new transfer).
- **T5 Requisitions.** The requesting location lists products and quantities (packs) and the location it asks.
  Number `STOCK_REQUISITION`. The supplier **fills** it into a transfer draft whose lines are picked FEFO at the source;
  partial fills allowed. Status OPEN → PARTIAL → FILLED from what non-cancelled transfers carry; CANCELLED by the
  requester while nothing has been sent.
- **T6 Rights.** `inventory.transfer` at the source to create, post and dispatch; `inventory.transfer` at the
  **destination** to receive, and the receiver must not be the dispatcher. `inventory.requisition` at the requesting
  location to request; filling one is creating a transfer (source rights). Reading: `inventory.read`.
- **T7 Locks.** Every multi-line move takes `lockProducts` (id order) first, then calls `transfer` per line.
  Documents lock with PESSIMISTIC_FORCE_INCREMENT and check `version + 1` (F97).

## Consequences
- New permissions `inventory.transfer`, `inventory.requisition`; series `STOCK_REQUISITION`.
- Each branch that sends to other branches needs an active IN_TRANSIT location (dev setup + admin note).
- Stock in transit is visible on the stock page as that branch's IN_TRANSIT location.

## Questions
- **Q-TRF 1** — Between branches, should the receiving manager also approve before stock is dispatched?
- **Q-TRF 2** — How long may stock sit in transit before it is flagged (days)?
- **Q-TRF 3** — Can a requisition ask any branch, or only its warehouse / head office?