# Follow-ups and open decisions

Everything we've consciously deferred, in one place. Each item has a step that owns it.
When an item is done, move it to the "Done" table with the commit/step, never just delete it.
Security/production gaps live in [standards.md → Known production gaps](standards.md#known-production-gaps-tracked-not-forgotten).
Decisions: [ADR-011](../adr/ADR-011-browser-sessions.md) sessions · [ADR-012](../adr/ADR-012-deployment-and-customer-isolation.md) deployment · [ADR-013](../adr/ADR-013-configurable-product.md) settings (amended by [ADR-018](../adr/ADR-018-platform-services.md)) · [ADR-016](../adr/ADR-016-retail-pos.md) POS · [ADR-017](../adr/ADR-017-user-administration.md) user admin.
Questions for Ramesh sir: [notes/questions-for-ramesh-sir.md](../notes/questions-for-ramesh-sir.md).

## Engineering follow-ups
| # | Item | Why it matters | Owner step |
| --- | --- | --- | --- |
| F6 | `correlationId` in logs and every problem response | Trace a user's error report to the log line. Audit rows already carry one per request (Step 7); logs and problem JSON don't yet | Next shared-kernel touch (G5) |
| F8 | `doc_series` numbering (BS calendar + fiscal year done in Step 7, File 5) | Gap-free invoice numbers per BS fiscal year | Step 7, File 6 |
| F9 | Public `api` interface for organization lookups | Other modules must not reach into `organization.internal` | When Step 7 needs it |
| F10 | `UnitCost` type / batch cost per pack unit | 2-dp per-tablet cost makes valuation drift | Step 7 |
| F11 | `CHECK (qty_on_hand >= 0)` and append-only `DENY`s on stock ledger | Database backstop for negative stock | Step 7 |
| F12 | Pagination on large lists | Unpaged lists don't scale | Step 6 onward |
| F14 | Maven Failsafe split (`test` = unit, `verify` = integration) | Fast feedback without Docker | When the suite gets slow |
| F15 | Counters (POS tills) as part of organization | Needed by cash sessions | POS step |
| F16 | PAN correction procedure (admin-only, audited) | PAN is immutable today | When first needed |
| F17 | Consider `PATCH` if PUT's "send every field" proves error-prone | Omitted fields are cleared by PUT | With frontend |
| F18 | Mobile login: access token + rotating refresh token | Phase 2 apps can't use browser cookies | Phase 2 (ADR-011) |
| F21 | **Integration API for hospitals** (FHIR-like `MedicationRequest`/`MedicationDispense`) + **API clients** (client id/secret or API keys, scoped, revocable) | Plug-and-play hospital systems (A7/B1) | Hospital phase; client auth designed in Step 4 |
| F22 | **Audit archiving** (yearly archive DB) + **database-size monitoring** (alert at 70%). Audit *writing* is done (F7) | Express 10 GB cap; ~10k+ audit rows/day; 5-year retention (Q17) | Before go-live |
| F23 | **Invoice rounding:** line amounts at full precision (4 dp), **total rounded once, HALF_UP**; lines printed at 2 dp | Discovery F4 | Pricing / invoicing |
| F24 | **Custom fields** (definition + value tables; display/search only) | Per-customer extras without forks (D1) | Step 6 |
| F25 | **Credit policy:** new credit only if balance + invoice ≤ limit **and** oldest unpaid invoice ≤ `credit.period-days` (45) from invoice date; else cash only | Discovery C2 | Distribution phase |
| F26 | Offline-capable POS | Cloud customers keep selling during internet outages | Phase 2 |
| F27 | Import tools (Excel templates: items, opening stock, customers, suppliers) | Every customer's old data differs (H3) | Before first go-live |
| F28 | Nepali + English UI (i18n from the first screen; errors translated by `code`) | Discovery E3 | Frontend |
| F29 | **IRD compliance:** tax invoice contents, sales/purchase registers, no deletion, CBMS sync, billing-software approval | Discovery F1, F5 | Research now; build with invoicing |
| F30 | Narcotics register template from the official DDA format | Discovery G1 | Research now; build with hospital/narcotics |
| F31 | Downtime procedure for cloud customers (manual bill book, later entry) | Internet outages (ADR-012) | Before first cloud go-live |
| F32 | Fleet deployment + upgrade scripts (one installation per customer) | ADR-012 | Before second customer |
| F33 | Role management UI (custom roles, permission picker; system roles read-only) | Customers define their own roles (A11) | After Step 4 |
| F35 | Unit-of-measure catalog (tablet, ml, g, piece, ...) for any dosage form | Liquids, powders, any form (B4) | Step 6 |
| F36 | HS code field on products (printed for branded/serial goods) | IRD Schedule 5/5B/6 amendment | Step 6 |
| F37 | Narcotic/psychotropic flag maintained as data by admins (list changes by gazette notice) | DDA list updates | Step 6 |
| F38 | CBMS sync as a per-customer setting (on above threshold) | Threshold differs per customer | Invoicing |
| F39 | Bill master view (Annex 5 fields), print-once + "Copy of Original" with print count, cancellation with reason, cancelled-bills and corrected-records reports | IRD EBP §6ङ–ट | Invoicing |
| F40 | Three invoice types by seller registration (Tax Invoice / Abbreviated / Invoice) + monthly Sales Book (Annex 6) | IRD EBP §6झ | Invoicing |
| F41 | CBMS client: outbox, retry-safe (101 = done), credit notes after bills, encrypted per-company portal credentials, BS dates | CBMS-API | Invoicing |
| F42 | Generic export of any list/table to Excel, XML, PDF | IRD EBP §6ठ | Frontend + reporting |
| F43 | In-app backup of database + log archive by an authorised user | IRD EBP §6ड | Ops / admin panel |
| F44 | Per-user audit trail report (view/print). Backend done: `GET /api/v1/audit?actorId=` (Step 7, 4c) | IRD EBP §6ञ | Step 7, File 7 (UI) + print with F42 |
| F45 | User manual (Nepali/English) + in-app help | IRD EBP §6ढ | Before certification |
| F46 | E-payment VAT refund data (Annex 8) to payment providers | IRD EBP §6त–थ | With QR/card payments |
| F47 | Software listing with IRD (Annex 1) and per-customer permits; ask whether each version must be re-listed | IRD EBP §3–4 | Business, start now |
| F48 | `billing` compliance-core module + golden-file snapshot tests + `compliance-version` setting | ADR-014 | Invoicing |
| F49 | Product `tax_category` + company `tax.registration-type` + automatic invoice type | ADR-015 | Step 6 + invoicing |
| F51 | Deployment runbook: clear `SPRING_SESSION` when `PharmaUserPrincipal` changes incompatibly | Old serialized sessions can fail to load | Before first deployment |
| F52 | Production behind a TLS proxy. Forwarded headers are trusted from private-network proxies since Step 7 (4a); TLS itself is still open | Otherwise no HSTS, and the CSRF cookie isn't `Secure` | Before first deployment |
| F53 | Frontend must not poll with the session cookie (or exclude polling endpoints from the idle timer) | Polling keeps sessions alive forever | Frontend step |
| F54 | Optional "max sessions per user" setting + "log out everywhere" | Unlimited parallel sessions today. The settings module exists now (one `SettingKey`) | When a customer asks |
| F57 | Block common/breached passwords with a bundled offline list (no external calls) | "Password@123" passes today | Before first customer |
| F58 | Scope-filtered lists: `GET /companies` for non-GLOBAL users, and branch/location lists showing only in-scope rows; frontend: show Edit only where the user's scope covers the record | Lists are GLOBAL-only or whole-company today | With the UI step |
| F59 | Actuator on an internal-only `management.server.port`; expose `metrics`/`prometheus` there only if needed | Defence in depth for cloud deployment | Deployment ADR |
| F60 | Break-glass runbook: reset one admin to a temporary password + must-change when no admin can log in | Bootstrap only runs on an empty user table | Before first customer |
| F61 | Describe problem-JSON error responses (4xx/5xx with `code`) in the OpenAPI document | Generated clients can type errors too | With the API client or later |
| F62 | Versioned images in a private registry + release workflow; customers pull, never build | Reproducible, auditable releases | Before first customer |
| F63 | Allowed scope levels per role (e.g. CASHIER only at LOCATION, SYSTEM_ADMIN only GLOBAL) | Prevent nonsensical grants | With the Users UI |
| F64 | Per-company setting overrides (e.g. a different discount limit per company) | Settings are global today; multi-company clients may need different limits | When a client asks / with multi-company POS |
| F65 | Move the copied `global(permission)` helper into `identity.api` (`HttpAuthorizationRules.global`) | Same code in OrganizationAccessRules and PlatformAccessRules | When a third module needs it |
| F66 | Force a password change for users whose password is shorter than a newly raised minimum | Raising the minimum applies to new passwords only | Before go-live, if the client raises it |
| F67 | → merged into **F22** (audit retention + archiving) | — | — |
| F68 | Emit `ACCOUNT_LOCKED` at the moment an account locks | Today only the `LOGIN_FAILED` rows show it; needs the failed-login SQL to report the lock transition | With the security review (G-items) |
| F69 | Company-scoped audit viewing (add `company_id` to audit rows) | Audit read is GLOBAL-only because rows don't record their company | When POS sales start writing audit rows (Step 11) |
| F70 | Map `ConstraintViolationException` to 400 `VALIDATION_FAILED` in `GlobalExceptionHandler` | A future `@Validated` service would return 500 instead of 400 | Next time GlobalExceptionHandler is touched |
| F71 | Admin screen to add / correct BS calendar years | Today a developer migration; a wrong month shifts every later date, so it needs a careful UI | After go-live, before the first yearly update |
| F72 | Mark calendar years OFFICIAL once checked against the printed calendar (Q-CAL-1) | Years 2070-2083 are PUBLISHED_SOURCES, 2084+ PROJECTED | After Ramesh sir checks (migration or the 5b confirm endpoint) |
| F73 | Email/SMS alerts (calendar check; later stock/expiry) | No notification channel yet; today in-app banners + server log warnings | When a notification channel is added |
| F-FE7 | Vitest `pool: 'vmThreads'` (or `isolate: false`) | jsdom is created once per test file (26% of test time) | When the frontend test suite gets slow |
F74: "Offline POS number blocks (doc_series_block) | Offline registers can't reach the counter (Q-POS-1) | When IRD answers Q-POS-1"
F-T1: "Shared organization test fixture (createCompany/createBranch) | Copied into several tests | Next test that needs it"
F65 (update): now three modules carry their own AuthorizationManager helpers (organization, platform, catalog). Move global/company/anyScope into identity.api before Step 9.
F75: concurrent category moves can exceed 3 levels (no lock). Admin-only and rare; revisit if categories are ever edited in bulk.
F77: cache barcode lookups (short TTL, evicted on product update) only if Step 10 measures the scan path as slow.
F78, search or filter products by custom field value (decide indexing once real fields exist), and F79, a guided "rename option" flow that rewrites stored values in one audited step, if grow-only proves too strict.
F-FE9, a polish pass on the catalogue screens (layout, empty states, Nepali labels) once Step 8's function is complete.
- **F65 (updated):** organization, platform and catalog each carry their own AuthorizationManager helpers
  (`global`, `company`, `anyScope`). Move them into `identity.api` before Step 9 adds a fourth module.
- **F75:** concurrent category moves can exceed 3 levels (no lock). Admin-only and rare; revisit if categories are ever bulk-edited.
- **F77:** cache barcode lookups (short TTL, evicted on product update) only if Step 10 measures the scan path as slow.
- **F78:** search/filter products by custom field value (decide indexing once real fields exist).
- **F79:** guided "rename option" flow for SELECT custom fields that rewrites stored values in one audited step.
- **F-FE9:** catalogue screens polish (layout, empty states, Nepali labels) once Step 8's function is complete.
F80, an Excel/CSV import for opening stock (ADR-021 S11).
F81, location lookup through organization.api (with an active check) instead of the inventory service's SQL count.
F65: "Five copies of principal/scope AuthorizationManager helpers (organization, platform, catalog, inventory) plus SearchText duplicated in inventory; move both to shared/identity.api right after Step 9."

## Business questions
### Open
| # | Question | Affects | Who |
| --- | --- | --- | --- |
| Q14 | **Release 1 scope:** which business goes live first? All three in ~3 months isn't achievable solo | Whole plan | Ramesh sir |
| Q2 | Gap-free numbering: confirmed "sequential per fiscal year" (EBP §6ङ); credit-note series rules still to confirm | `doc_series` | IRD / accountant |
| Q15 | Abbreviated tax invoice value limit (VAT Rule 17); VAT status of medicines | Invoice types | Accountant / VAT Rules |
| Q16 | ✅ Answered: official DDA retailer and wholesale record formats (see compliance doc) | — | — |
| Q19 | Does each new software version need re-listing with IRD? How does IRD test "log archive" on SQL Server Express? | Release process, certification | IRD |
| Q20 | Source of the "NPR 10 crore from FY 2083/84" CBMS threshold | Customer onboarding | Find circular |
| Q-CAL-1…4 | Check the BS calendar data against the printed calendar; who checks yearly; how far back; one source for adbs + PharmaPlus | Calendar, fiscal year, invoice numbering | Ramesh sir ([notes](../notes/questions-for-ramesh-sir.md)) |
| Q17 | Record retention: 5 years? (verify legally) | Archiving, deletion policy | Research |
| Q18 | First hospital system to pilot the integration API | F21 | When a hospital customer signs |
| Q21 | Is MRP VAT-inclusive for 13% items (VAT back-calculated from MRP)? | Pricing, rounding (F23), ADR-015 | Accountant |
| Q22 | Which buyer details are mandatory on a full tax invoice (name/address/PAN), and for which buyers? | Checkout validation, ADR-015 | VAT Rule 17 |
| Q23 | Default tax category per product type (medicines exempt; cosmetics, supplements, devices 13%?) | Product master defaults | Accountant / VAT Act Schedule 1 |
- Q-POS-1 … Q-POS-4: see ADR-016 "Open questions" (IRD number blocks offline, CBMS after sync, offline capacity, extra override actions).

### Answered (discovery, Gopal Shah, 2026-12-01)
| # | Question | Answer → default |
| --- | --- | --- |
| Q1 | Rounding | HALF_UP, **add then round once**; lines printed at 2 dp (F23) |
| Q3 | PAN format | 9 digits now; may grow later (change path: `OrganizationLimits` + migration) |
| Q4 | DDA licence per branch? | **One per company.** Bills show company DDA licence + PAN/VAT |
| Q5 | Near-expiry warning | **1 month** (setting) |
| Q6 | Sale units | Box, strip, single unit; also liquids, powders, any form (F35) |
| Q7 | Hospital receivers / ward store | OPD, wards, ER, OT, public; **both** ward sub-store and issue-to-patient, each switchable |
| Q8 | Challan before invoice? | **Yes**, challan first, invoice later; printed together |
| Q10 | Idle logout | **10 min** (setting) |
| Q11 | Max login length | **24 h**, 0 = unlimited (setting) |
| Q12 | Lockout | **5 failures → 15 min** (setting) |
| Q13 | Roles | Starter: pharmacist/cashier, admin; customers define more (F33) |
| Q9 | BS month lengths source | Team's adbs data, cross-checked with 3 open-source datasets (Step 7); official check pending → Q-CAL-1 |
| — | Minimum password length | Setting `security.password.min-length`, default 10, allowed 10–64 (Step 7) |
| — | Deployment | Cloud-first, on-prem capable, one installation per customer (ADR-012) |
| — | Database | SQL Server Express (free) for now |
| — | Hospital integration | Plug-and-play via API (F21) |
| — | Credit | Limit **and** 45 days from invoice date (F25) |
| — | Volumes | ~10k–100k audit rows; < 1,000 customers per location (F22) |
| — | Backups | Daily |

## Before the first customer deployment (release gate)
| Item | Why |
| --- | --- |
| G6 rate limiting on login and the API (per IP + per user) | lockout alone can't stop distributed guessing or bcrypt CPU exhaustion |
| F52 TLS proxy + forward headers | HSTS, Secure CSRF cookie |
| F57 common/breached password list | policy alone allows "Password@123" |
| F59 actuator on an internal port | defence in depth |
| F60 break-glass admin reset runbook | recovery when no admin can log in |
| F51 runbook: clear SPRING_SESSION when the principal changes | avoid broken sessions after upgrades |
| ✅ F34 end sessions on role change / deactivation (done, Step 6) | revocation takes effect immediately |
| Bootstrap variables removed after first start | temporary password must not linger |
| `PP_API_DOCS_ENABLED` unset/false | the API map must not be public |
| Q-CAL-1 done: calendar years checked and confirmed `OFFICIAL` (F72) | wrong month lengths = wrong fiscal year and invoice numbers |
| F22 audit retention decided (Q17) | the audit table grows forever on SQL Server Express (10 GB) |
| Calendar readiness shows OK or a known REVIEW_NEEDED | a missing next year stops dating on New Year's day |

## Done
| # | Item | Closed in |
| --- | --- | --- |
| F1 | Schema guard test | Step 3, File 9 |
| F2 | `TextTest` | Step 3, File 9 |
| — | Race on duplicate codes → 409 instead of 500 | Step 3, File 6a |
| — | `LocationType` and limits moved to `api` (module boundary) | Step 3, File 5a |
| — | Error `code` overwritten by a detail key → reserved keys skipped | Step 3, live walkthrough |
| — | Spring MVC errors had no `code` / leaked "No static resource" | Step 3, live walkthrough |
| — | Clock microseconds vs `DATETIME2(3)` → millisecond clock | Step 3, live walkthrough |
| — | Dev SQL Server and API on all interfaces → bound to 127.0.0.1 | Step 3 wrap-up |
| F3 | `AccessDeniedException` → 403 and `AuthenticationException` → 401 in `GlobalExceptionHandler` | Step 4 (`ProblemSecurityHandlers` → problem JSON 401/403) |
| F4 | `auditorProvider` returns the logged-in user (`"system"`/`"scheduler"` for jobs) | Step 4 (auditor = logged-in username) |
| F5 | Permission + scope checks on every endpoint | Step 4, File 11 (per-module `HttpAuthorizationRules` + `ScopeAccess`) |
| F7 | Business audit trail writes to `audit_log` | Step 7, File 4 (audit writer + entries for sign-in, users, overrides, organization, settings, calendar) |
| F13 | OpenAPI / Swagger documentation | Step 5, File 3 (springdoc, local only) |
| F19 | Replace TEMPORARY allow-all `SecurityConfig` | Step 4, File 5 |
| F20 | **Settings module**: typed, per company, admin panel, audited; move `pharmaplus.security.*` into it | Step 7, Files 1–3 (global settings with security floors; per-company overrides → F64) |
| F34 | End a user's sessions when their roles change or they're deactivated | Step 6 (every role change / reset / deactivation ends the user's sessions) |
| F50 | Password policy: min length, **max 72 bytes UTF-8** (bcrypt limit), not equal to username; enforced on set/change | Step 4, File 8 |
| F55 | Write login success, failure and lock events to `audit_log`; then remove `AppUser.recordFailedLogin` duplication | Step 7, File 4b (`LOGIN_SUCCEEDED` / `LOGIN_FAILED`; `ACCOUNT_LOCKED` → F68) |
| F56 | Admin "unlock user" + view lock status in user management | Step 6, File 5 (unlock + lock status in user admin) |
| — | `backend/target/` was tracked by git → removed, `.gitignore` updated | Step 7, File 4b |

### Since Step 9

- **F65** — ✅ Closed (merged before Step 10): `ScopedAccess` helpers in `identity.api`, public `shared.text.SearchText`; the five access-rule classes are now URL tables.
- **F80** — Excel import of opening stock (bulk entry for a new shop instead of typing every batch).
- **F81** — Inventory checks locations with its own SQL; route that check through the organization module's API instead.
- **F82** — The opening-window check counts ledger rows, so a sale committing at the same moment can slip past it. Acceptable: opening is a one-time setup step. If it ever matters, take a location app lock.
- **F83** — Inventory screens look products up through catalogue endpoints, so a role with `inventory.read` but no `catalog.read` can't search. Add an inventory-scoped lookup if such a role appears.
- **F84** — The adjustment picker lists batches with zero balance. Hide them (or sort them last) unless the adjustment adds stock.
- **F85** — Unit cost on opening-stock lines, so opening stock has a value.
- **F86** — Move `page` / `checkVersion` / `saveChecked` from catalogue `MasterSupport` and `SupplierService` into `shared.persistence`.
- **F87** — Procurement and sales reuse `GET /api/v1/inventory/locations` (filtered by `inventory.read`). Add a module-scoped list if a role ever gets procurement or sales rights without `inventory.read`.
- **F88** — ✅ Closed in Step 11 (3): real supervisor override end-to-end (`SalesHttpIntegrationTest`, `IdentityTestUsers`).
- **F89** — App-lock SQL is duplicated (inventory, sales). Move to `shared.db.AppLocks.exclusive(resource)` with the implicit-transaction table read built in. Done when both call sites use it.
- **F90** — `money()` in `sales/salesApi.ts` duplicates `procurement/format.ts`. Move both to `src/shared/format.ts`.
- **F91** — Invoice seller block is read live from the organization. Snapshot seller name/address onto `sales_invoice` at issue if Q-SAL 7 says reprints must show the issuer as it was.
- **F92** — Frontend suite: try Vitest `isolate: false` (~3 s faster) after checking no tests share module state.

- **F97** — `GoodsReceiptRepository.lockById` uses PESSIMISTIC_WRITE: a lines-only edit doesn't bump the version, so a
  stale second editor can overwrite the first. Switch to PESSIMISTIC_FORCE_INCREMENT (+ `version + 1` check) and add a
  two-editors test. Check `PurchaseOrderRepository` for the same.

  - **F93** — Invoice and credit-note prints share the same counter logic (`InvoicePrintService`, `ReturnPrintService`). Fold into one `PrintLog` helper when a third document prints.
- **F94** — Invoice page shows "Return items" to everyone with `sales.read`; hide it with `can(me, SALES_RETURN)` as the goods-receipt page now does.
- **F95** — (not needed: `BaseEntity.getUpdatedBy()` exists, so the last editor can't post either.)
- **F96** — Procurement HTTP tests copy receipt helpers (`supplier`, `product`, `pack`, `series`, receipt posting). Extract `ProcurementTestData` when a third test needs them.
- **F97** — ✅ Closed in Step 12 (7): goods receipts lock with FORCE_INCREMENT; two-editors test.

- **F98** — `SupplierReturnService.list` has no HTTP test; add one (it hid the text-block spacing bug).
- **F99** — Shared pickers (`ProductSearch`, pack pickers) live in `procurement/pickers`; inventory and sales reuse
  them. Move to `src/shared/pickers` with neutral labels (with F90's `format.ts`).
- **F100** — Transfer editor shows a generic hint; show the actual kind (within / between branches) once the
  source location's branch is loaded.
- **F101** — Stock in transit has no age warning yet (see Q-TRF 2).