# ADR-014: Compliance core module and two-tier versioning

**Status:** Accepted, 2026-12-01 (re-listing policy pending IRD confirmation, Q19)

## Context
IRD lists billing software by version (EBP §2क, §3). Re-listing for every release would block routine
updates; silently changing billing behaviour would break compliance.

## Decision
- Everything IRD regulates lives in one **`billing` module** (compliance core): invoice creation, numbering,
  immutability, cancellation/credit notes, print templates, bill master view, CBMS mapping and sync.
- **Two versions:** `compliance-version` (IRD-listed, e.g. 1.0) and the application build version (e.g. 1.0.7).
  Routine releases change only the build version.
- **Golden-file snapshot tests** for CBMS payloads, invoice print output and numbering. A snapshot change is the
  signal to assess whether a compliance-version bump and IRD re-listing are needed.
- Changes under `billing/` need a second review and a commit note: `compliance impact: none | re-listing required`.

## Consequences
- Non-billing features (inventory, reports, UI) ship freely.
- A `compliance-version` bump is a deliberate, documented event with its own release checklist.