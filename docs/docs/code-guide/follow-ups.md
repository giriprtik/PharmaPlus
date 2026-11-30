# Follow-ups and open decisions

Everything we've consciously deferred, in one place. Each item has a step that owns it.
When an item is done, move it to the "Done" table with the commit/step, never just delete it.
Security/production gaps live in [standards.md → Known production gaps](standards.md#known-production-gaps-tracked-not-forgotten).

## Engineering follow-ups
| # | Item | Why it matters | Owner step |
| --- | --- | --- | --- |
| F1 | Schema guard test: Money/Qty columns are `DECIMAL(19,4)`, `BaseEntity` columns exist, `OrganizationLimits` = column lengths | Catches drift between code and migrations | Step 3, File 9 |
| F2 | `TextTest` (code normalisation, Locale.ROOT, lengths, digits) | Shared helper used by every module | Step 3, File 9 |
| F3 | `AccessDeniedException` → 403 and `AuthenticationException` → 401 in `GlobalExceptionHandler` | Otherwise security errors become 500s | Step 4 |
| F4 | `auditorProvider` returns the logged-in user (and `"system"`/`"scheduler"` for jobs) | `created_by` currently always `"system"` | Step 4 |
| F5 | Permission + scope checks (company/branch/location) on every endpoint | Today any caller can act on any company | Step 4 |
| F6 | `correlationId` in logs and every problem response | Trace a user's error report to the log line | Step 5 |
| F7 | Business audit trail writes to `audit_log` (create/update/deactivate of master data) | Who changed what, provably | Step 5 |
| F8 | BS calendar, fiscal year, `doc_series` numbering | Invoices need gap-free numbers per BS fiscal year | Step 5 |
| F9 | Public `api` interface for organization lookups (e.g. "is this location sellable?") | Inventory/POS must not reach into `organization.internal` | When Step 7 first needs it |
| F10 | `UnitCost` type / batch cost per pack unit | 2-dp per-tablet cost makes stock valuation drift | Step 7 |
| F11 | `CHECK (qty_on_hand >= 0)` and append-only `DENY`s on stock ledger | Database backstop for negative stock | Step 7 |
| F12 | Pagination on large lists (products, parties, documents) | Unpaged lists don't scale | Step 6 onward |
| F13 | OpenAPI / Swagger documentation of the API | Frontend and testers need a contract | Before frontend work |
| F14 | Maven Failsafe split: `test` = unit, `verify` = integration | Fast feedback without Docker | When the suite gets slow |
| F15 | Counters (POS tills) as part of organization | Needed by cash sessions | POS step |
| F16 | PAN correction procedure (admin-only, audited) | PAN is immutable today | When first needed |
| F17 | Consider `PATCH` (partial update) if PUT's "send every field" proves error-prone for clients | Omitted fields are cleared by PUT | Revisit with frontend |

## Business questions to confirm (questionnaire)
| # | Question | Affects | Questionnaire |
| --- | --- | --- | --- |
| Q1 | Rounding: HALF_UP, per line then sum? | `Money`, invoices | F-1 |
| Q2 | IRD-approved billing needed? Exact gap-free numbering rule? | `doc_series`, invoice format | F-1 |
| Q3 | PAN = 9 digits and also the VAT number? | `company.pan_vat_no` | F-1, G-2 |
| Q4 | Does each branch have its own DDA licence? Which numbers go on bills? | `branch.dda_license_no`, print templates | G-2 |
| Q5 | Near-expiry warning: 3, 6 or 9 months? | Batch status | B-3 |
| Q6 | Box / strip / tablet levels in use? | Pack units | B-4 |
| Q7 | Hospital: who receives medicines; ward sub-stores or issue-to-patient? | Location types, movement types | B-5, B-6 |
| Q8 | Challan before invoice? | `IN_TRANSIT` flow | C-4 |
| Q9 | Authoritative source for BS month lengths | Calendar | (accountant / IT) |

## Done
| # | Item | Closed in |
| --- | --- | --- |
| — | Race on duplicate codes → 409 instead of 500 | Step 3, File 6a |
| — | `LocationType` and limits moved to `api` (module boundary) | Step 3, File 5a |
| — | Error `code` could be overwritten by a detail key → reserved keys skipped, `code` set last | Step 3, live walkthrough |
| — | Spring MVC errors had no `code` and leaked "No static resource" → codes added, wording replaced | Step 3, live walkthrough |
| — | Clock microseconds vs `DATETIME2(3)` → clock ticks in milliseconds | Step 3, live walkthrough |