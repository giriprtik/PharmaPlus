# ADR-019: Document numbering

**Status:** Accepted · **Date:** 2026-12-03 · **Related:** ADR-014, ADR-015, ADR-016, F8, Q2, Q-POS-1

## Context
IRD (EBP §6ङ) requires invoice numbers to be sequential per fiscal year, with no gaps; cancelled invoices keep their number.
Branches often print their own series; offline POS will need number blocks (Q-POS-1, unanswered).

## Decisions
| # | Decision | Why |
| --- | --- | --- |
| N1 | Series = company + optional branch + `DocType` + pattern + width; counter per series and BS fiscal year | numbers restart each fiscal year; branches may print their own |
| N2 | Branch series wins over the company series; none → `SERIES_NOT_CONFIGURED` | one rule, no guessing |
| N3 | Numbers are taken inside the posting transaction (`Propagation.MANDATORY`), `UPDATE … OUTPUT` under a row lock | a rolled-back posting returns its number: gap-free |
| N4 | The year's counter is created on first use under `UPDLOCK, HOLDLOCK` | two first postings of the year can't both create it |
| N5 | Pattern tokens `{SEQ}` (once) + `{FY}` or `{FY_SHORT}` (once); literals A-Z 0-9 - / .; ≤ 40 chars, number ≤ 50 | a number without its year would repeat every year; printable everywhere |
| N6 | Exhausted series = error, never widened silently | a changed number format mid-year confuses IRD reconciliation |
| N7 | `DENY DELETE` on series and counters to the app login | deleting a counter would restart numbering |
| N8 | Fiscal year from the **document date** (BS), not today | back-dated documents number in their own year |
| N9 | Format reads and format changes take the same counter lock (posting: lock → read pattern → take; admin update: lock → check "in use" → change) | the first number of a year can't be issued in a format that's being changed |
| N10 | Admin API under `/api/v1/numbering/companies/{companyId}/series`, permission `platform.numbering.manage` checked against the company in the URL | company owners manage their own series; `/api/v1/companies/**` is closed by `OrganizationAccessRules` |

## Open
- Q2: credit notes (`SALES_RETURN`) in their own series (default) or the invoice series?
- Q-POS-1: offline registers need pre-allocated blocks; if IRD allows blocks, add a `doc_series_block` table (F74).
- Cancelled documents keep their number: enforced by the invoicing module (no deletes, status CANCELLED).