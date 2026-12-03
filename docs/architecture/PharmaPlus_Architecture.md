# PharmaPlus — Architecture & Design (UML, ERD, State Flows)

Nov 30, 2026 · @Pratik Giri

## 1. Purpose and architecture drivers

PharmaPlus is one modular monolith (Java 21 + Spring Boot + SQL Server + React/TS). A single batch-level stock ledger and posting engine serves three deployment profiles: **Distribution**, **Retail Pharmacy** and **Hospital Pharmacy**. Every diagram below follows from Project Document Rev 2. Anything that depends on a questionnaire answer still pending is flagged in Section 10.

**Drivers, in priority order**

1. **Stock and money integrity.** Append-only ledgers, atomic posting, no silent edits, idempotent posting (Rev 2 §4.4–4.5).
2. **Small team (solo today).** Modular monolith, one database per install, clear module seams so a second dev can join without re-learning everything.
3. **Three profiles, one engine.** Profile flags switch features on; they never fork code.
4. **Integration-ready, not integrated.** PatientLookup seam, `external_id` + `source` columns, IRD/DDA behind ports (§4.6, §2.3).
5. **Hybrid hosting.** Same build runs in the cloud or on-prem (Windows or Linux). SQL Server Express limits shape storage decisions (§5.3).
6. **Regulated data.** Narcotics register, patient data, audit trail and AD/BS dates from day one.

**How to read this pack.** Diagrams are Mermaid, so the source can be copied straight into the repo under `/docs/architecture`. UML notation: `<|--` inheritance, `*--` composition, `o--` aggregation, `-->` dependency/association.

| Profile | Sells to | Turned on by | Key extra workflows |
| --- | --- | --- | --- |
| Distribution | Pharmacies, hospitals, clinics (B2B) | `profile.distribution=true` | Price lists/schemes, credit limit, salesperson, challan, collections |
| Retail Pharmacy | Walk-in customers | `profile.retail=true` | POS, counter sessions, cash closing, prescriptions |
| Hospital Pharmacy | Wards/OPD/ER/OT + optional public window | `profile.hospital=true` | Indents, sub-stores, narcotics register, dispense slip handoff |

## 2. System context (C4 level 1)

PharmaPlus is the system of record for stock, sales and dispensing. Every external system sits behind an adapter, and none of them is needed for the MVP to run.

```mermaid
flowchart LR
    subgraph People
        OWN[Owner / Management]
        PHA[Chief Pharmacist]
        SAL[Sales / Distribution Mgr]
        PUR[Purchase Mgr]
        STO[Store / Warehouse In-charge]
        CTR[Counter / Cashier]
        ACC[Accountant]
        WRD[Ward / OPD / ER / OT Nurse]
        ADM[IT / System Admin]
    end

    PP((PharmaPlus<br/>Distribution + Pharmacy<br/>+ Hospital profile))

    OWN -->|dashboards, approvals| PP
    PHA -->|verify Rx, dispense, narcotics| PP
    SAL -->|orders, invoices, collections| PP
    PUR -->|PO, GRN, supplier returns| PP
    STO -->|receive, transfer, count, quarantine| PP
    CTR -->|POS billing, returns, cash closing| PP
    ACC -->|vouchers, ledgers, tax reports| PP
    WRD -->|raise indents| PP
    ADM -->|users, roles, backups| PP

    PP -.->|PatientLookup seam - Phase 2| HIS[Hospital Information System]
    PP -.->|invoice sync - when certified| IRD[IRD e-billing / CBMS]
    PP -.->|reports / registers| DDA[DDA - Dept. of Drug Administration]
    PP -.->|QR / card payments| PAY[Payment gateway / Fonepay QR]
    PP -.->|optional export| TAL[Tally / external accounting]
    PP -->|SMS / email alerts| MSG[SMS / Email provider]
    PP -->|printers, barcode scanners| HW[Counter hardware]
```

Dotted lines are integrations that are deferred or dependent on approval (Rev 2 §2.3). Until a certified API exists, each one is a port with a **file/report export** adapter.

Open questions in this view: whether Tally export is needed (questionnaire F-2), whether IRD-approved billing is mandatory (F-1), and the HIS timeline (H-4).

## 3. Containers and deployment

Every install has exactly four runtime pieces: Nginx, one Spring Boot JAR, one authoritative SQL Server database and a file store. Redis and a separate worker are optional and can wait for a measured need.

### 3.1 Container view (C4 level 2)

```mermaid
flowchart TB
    U[Browser - React + TypeScript SPA<br/>MUI / AntD, i18n ne/en, AD-BS date picker]
    subgraph Host["App host (Docker or Windows service)"]
        NG[Nginx<br/>TLS, static SPA, /api proxy, rate limit]
        API[PharmaPlus API - Spring Boot JAR<br/>REST + OpenAPI, Spring Security<br/>modular monolith]
        JOB[Scheduler / Outbox relay<br/>same JAR, @Scheduled]
    end
    DB[(SQL Server<br/>single authoritative DB<br/>Flyway-managed schema)]
    FS[[File store<br/>scanned Rx, exports, backups<br/>disk or S3-compatible]]
    RD[(Redis - optional<br/>cache, rate-limit buckets)]
    PR[Print agent / browser print<br/>thermal + A4/A5]

    U -->|HTTPS| NG
    NG -->|/api/*| API
    NG -->|/*| U
    API -->|JDBC, least-privilege login| DB
    JOB -->|outbox, backups trigger, expiry alerts| DB
    API --> FS
    API -.-> RD
    U --> PR
```

| Container | Tech | Responsibility | Scales by |
| --- | --- | --- | --- |
| SPA | React 18 + TS, Vite, React Query, MUI/AntD | Screens per role; offline is out of MVP scope | CDN/Nginx static |
| API | Java 21, Spring Boot 3.x, JPA + JDBC for hot paths | All business rules and transactions | Vertical first; stateless, so a second node is possible later |
| Scheduler | Same JAR, `@Scheduled` + ShedLock | Outbox relay, expiry flags, reorder alerts, backup trigger | Runs on one node only |
| SQL Server | Express / Standard (decision pending) | System of record | Edition upgrade |
| File store | Local disk or MinIO/S3 | Scans, exports, backup copies | Disk |

### 3.2 Deployment modes

```mermaid
flowchart LR
    subgraph Cloud["Mode A - Cloud"]
        C1[Nginx + API container] --> C2[(SQL Server VM / managed)]
        C2 --> C3[[Encrypted backup bucket]]
    end
    subgraph OnPrem["Mode B - On-prem (typical hospital)"]
        O1[Windows/Linux server<br/>Nginx + API] --> O2[(SQL Server Express/Std)]
        O2 --> O3[[Local backup disk]]
        O3 -->|encrypted off-site copy| O4[[Cloud bucket]]
        LAN[Counter & ward PCs on LAN] --> O1
    end
    subgraph Hybrid["Mode C - Hybrid"]
        H1[Branch PCs] -->|VPN / WireGuard| H2[Central API]
        H2 --> H3[(One authoritative DB)]
    end
```

Rules (Rev 2 §5.2–5.4):

- One authoritative database per customer install. No multi-master sync, and no offline POS in the MVP.
- SQL Server is never exposed publicly. Access goes through VPN or allowlist only, with separate logins for the runtime and for migrations.
- Express has no SQL Agent, so backups run through Windows Task Scheduler or cron calling `sqlcmd BACKUP`. They follow 3-2-1, with a restore drill before go-live.
- Files never go in the database, which protects the Express 10 GB data-file cap.

## 4. Modular monolith: modules, layout, dependency rules

There are 16 modules in four layers, and dependencies only point downward. Inventory is the single owner of stock, so Sales, POS and Indent ask it to move stock and never write the ledger themselves. Enforce this with **Spring Modulith** (or ArchUnit) tests from Week 1.

### 4.1 Module dependency map

```mermaid
flowchart TB
    subgraph L1["Workflow modules (profile-gated)"]
        PROC[procurement<br/>PO, GRN, purchase invoice, supplier return]
        DIST[distribution<br/>order, wholesale invoice, challan, collection]
        POS[pos<br/>counter session, retail sale, refund, cash close]
        RX[prescription<br/>Rx, verification, dispense]
        HOSP[hospital<br/>indent, sub-store issue, narcotics register]
        RET[returns<br/>customer/supplier return, recall, disposal]
    end
    subgraph L2["Core engines"]
        INV[inventory<br/>stock ledger, FEFO allocator, batches, transfers, counts]
        PRICE[pricing<br/>price lists, schemes, discounts, tax calc]
        ACCT[accounting<br/>vouchers, GL, AR/AP, credit control]
        PAT[patient<br/>PatientLookup seam]
    end
    subgraph L3["Master data"]
        PROD[product<br/>medicine, generic, pack units, barcode]
        PARTY[party<br/>supplier, customer, salesperson]
        ORG[organization<br/>company, branch, location, counter, FY]
    end
    subgraph L4["Platform / shared kernel"]
        IAM[identity<br/>users, roles, permissions, scopes]
        AUD[audit<br/>append-only audit log]
        NUM[numbering<br/>doc series per branch/FY]
        CAL[calendar<br/>AD-BS conversion, Nepal TZ]
        OUT[outbox / events]
        RPT[reporting<br/>read models, exports]
        CMP[compliance<br/>IRD/DDA ports, registers]
    end

    PROC --> INV
    DIST --> INV
    POS --> INV
    HOSP --> INV
    RET --> INV
    RX --> INV
    RX --> PAT
    HOSP --> PAT
    DIST --> PRICE
    POS --> PRICE
    PROC --> ACCT
    DIST --> ACCT
    POS --> ACCT
    RET --> ACCT
    INV --> PROD
    INV --> ORG
    PRICE --> PROD
    PRICE --> PARTY
    ACCT --> PARTY
    L2 --> L4
    L3 --> L4
```

**Cross-module rules**

- A module exposes a `api` package (interfaces + DTOs). Its `internal` package is private, and no other module imports another's entities or repositories.
- Synchronous calls go through the `api` interface inside the same transaction: posting a sale calls `StockService.allocateAndIssue(...)`.
- Side effects after commit (accounting post, alerts, audit read model) go out as domain events through the **transactional outbox**.
- Profile gating: `@ConditionalOnProperty("pharmaplus.profile.hospital")` on controllers and on menu metadata. Tables always exist, so switching a profile on later needs no migration.

### 4.2 Backend package layout

```text
pharmaplus-api/
└─ src/main/java/np/pharmaplus/
   ├─ PharmaPlusApplication.java
   ├─ shared/            # kernel: Money, Qty, BsDate, DocumentNo, BaseEntity, errors
   ├─ platform/          # identity, audit, numbering, calendar, outbox, config
   ├─ organization/
   ├─ product/
   ├─ party/
   ├─ inventory/
   │  ├─ api/            # StockService, FefoAllocator, StockQuery, DTOs, events
   │  ├─ internal/
   │  │  ├─ domain/      # Batch, StockLedgerEntry, StockBalance, Transfer
   │  │  ├─ service/
   │  │  └─ persistence/ # JPA repos + JDBC for ledger hot path
   │  └─ web/            # REST controllers
   ├─ pricing/  procurement/  distribution/  pos/  prescription/
   ├─ hospital/  returns/  accounting/  patient/  compliance/  reporting/
└─ src/main/resources/db/migration/   # V001__baseline.sql ...
```

### 4.3 Request layering inside a module

```mermaid
flowchart LR
    C[Controller<br/>DTO validation, @PreAuthorize] --> AS[Application service<br/>@Transactional, orchestration, idempotency]
    AS --> D[Domain model<br/>invariants, state transitions]
    AS --> P[Ports: other modules' api]
    AS --> R[Repository<br/>JPA / JDBC]
    AS --> O[Outbox writer]
    R --> DB[(SQL Server)]
    O --> DB
```

Frontend mirrors this with feature folders: `src/features/{pos,inventory,indent,...}`, a shared `api/` client generated from OpenAPI, and route guards driven by permissions from `/me`.

## 5. Domain model (UML class diagrams)

All stock lives at **Batch × Location** grain, and all movements are `StockLedgerEntry` rows that reference the document that caused them. Every business document extends one abstract `BusinessDocument`, which gives one numbering, approval, posting and reversal mechanism for all of them.

### 5.1 Product, batch and inventory

```mermaid
classDiagram
    direction LR
    class Product {
        +Long id
        +String code
        +String brandName
        +Long genericId
        +Long manufacturerId
        +DosageForm form
        +String strength
        +ScheduleClass schedule
        +boolean narcotic
        +boolean coldChain
        +TaxClass taxClass
        +String ddaRegNo
        +boolean active
    }
    class Generic {
        +Long id
        +String name
        +String composition
    }
    class PackUnit {
        +Long id
        +String name
        +int level
        +BigDecimal factorToBase
        +String barcode
        +boolean sellable
    }
    class Batch {
        +Long id
        +String batchNo
        +LocalDate mfgDate
        +LocalDate expiryDate
        +Money mrp
        +Money costPrice
        +BatchStatus status
        +isSellable(today) boolean
    }
    class Location {
        +Long id
        +Long branchId
        +LocationType type
        +String code
        +boolean allowsSale
    }
    class StockBalance {
        +Long batchId
        +Long locationId
        +BigDecimal qtyOnHand
        +BigDecimal qtyReserved
        +byte[] rowVersion
    }
    class StockLedgerEntry {
        +Long id
        +Long batchId
        +Long locationId
        +MovementType type
        +BigDecimal qtyIn
        +BigDecimal qtyOut
        +BigDecimal runningBalance
        +String docType
        +Long docId
        +Long docLineId
        +Instant postedAt
        +Long postedBy
    }
    class FefoAllocator {
        <<service>>
        +allocate(productId, locationId, baseQty) List~Allocation~
    }
    class StockService {
        <<service>>
        +receive(GrnLine)
        +issue(List~Allocation~, DocRef)
        +transfer(TransferLine)
        +adjust(AdjustmentLine, reason)
        +reverse(DocRef)
    }
    class BatchStatus {
        <<enumeration>>
        AVAILABLE
        QUARANTINED
        RECALLED
        EXPIRED
        BLOCKED
    }
    class LocationType {
        <<enumeration>>
        WAREHOUSE
        RETAIL_COUNTER_STORE
        MAIN_STORE
        OPD
        IPD_WARD
        ER
        OT
        QUARANTINE
        DISPOSAL
    }
    Generic "1" --> "*" Product
    Product "1" *-- "1..*" PackUnit
    Product "1" *-- "*" Batch
    Batch "1" --> "*" StockBalance
    Location "1" --> "*" StockBalance
    StockBalance "1" --> "*" StockLedgerEntry : derived from
    Batch --> BatchStatus
    Location --> LocationType
    FefoAllocator ..> StockBalance : reads
    StockService ..> StockLedgerEntry : appends
    StockService ..> FefoAllocator
```

- **Base unit rule:** all quantities are stored in the smallest sellable unit (tablet, ml). `PackUnit.factorToBase` converts box to strip to tablet (questionnaire B-4).
- `StockBalance` is a projection. The ledger is the truth, and `StockBalance` can be rebuilt from it at any time. It exists for fast FEFO reads and as the optimistic-lock target (`rowversion`).

### 5.2 Business documents (shared lifecycle)

```mermaid
classDiagram
    class BusinessDocument {
        <<abstract>>
        +Long id
        +String docNo
        +Long branchId
        +Long fiscalYearId
        +LocalDate docDateAd
        +String docDateBs
        +DocStatus status
        +String idempotencyKey
        +Long createdBy
        +Long approvedBy
        +Long postedBy
        +Long reversalOfId
        +byte[] rowVersion
        +submit()
        +approve(user)
        +post()
        +cancel(reason)
        +reverse(reason) BusinessDocument
    }
    class DocumentLine {
        <<abstract>>
        +Long id
        +int lineNo
        +Long productId
        +Long packUnitId
        +BigDecimal qty
        +BigDecimal baseQty
        +Money rate
        +Money discount
        +Money taxAmount
        +Money lineTotal
    }
    class PurchaseOrder
    class GoodsReceipt {
        +Long supplierId
        +String supplierInvoiceNo
    }
    class GrnLine {
        +String batchNo
        +LocalDate expiry
        +Money mrp
        +BigDecimal freeQty
    }
    class SalesInvoice {
        +SaleChannel channel
        +Long customerId
        +Long salespersonId
        +PaymentMode mode
        +Money grandTotal
    }
    class SalesLine {
        +Long batchId
        +Long locationId
    }
    class DeliveryChallan
    class Collection
    class WardIndent {
        +Long requestingLocationId
        +Long patientId
        +Priority priority
    }
    class IndentIssue
    class Prescription
    class Dispense
    class ReturnNote {
        +ReturnKind kind
        +Long originalDocId
    }
    class StockTransfer
    class StockAdjustment {
        +AdjReason reason
    }
    class Voucher
    class DocStatus {
        <<enumeration>>
        DRAFT
        SUBMITTED
        APPROVED
        POSTED
        CANCELLED
        REVERSED
    }
    BusinessDocument <|-- PurchaseOrder
    BusinessDocument <|-- GoodsReceipt
    BusinessDocument <|-- SalesInvoice
    BusinessDocument <|-- DeliveryChallan
    BusinessDocument <|-- Collection
    BusinessDocument <|-- WardIndent
    BusinessDocument <|-- IndentIssue
    BusinessDocument <|-- Dispense
    BusinessDocument <|-- ReturnNote
    BusinessDocument <|-- StockTransfer
    BusinessDocument <|-- StockAdjustment
    BusinessDocument <|-- Voucher
    BusinessDocument "1" *-- "1..*" DocumentLine
    DocumentLine <|-- GrnLine
    DocumentLine <|-- SalesLine
    PurchaseOrder "1" --> "*" GoodsReceipt : fulfilled by
    SalesInvoice "1" --> "0..1" DeliveryChallan
    WardIndent "1" --> "*" IndentIssue : partially issued by
    Prescription "1" --> "*" Dispense : partial fills
    ReturnNote --> SalesInvoice : against
    BusinessDocument --> DocStatus
```

JPA mapping: use **one table per concrete document** (`sales_invoice`, `grn`...), with `@MappedSuperclass` for the base. Avoid JPA inheritance joins. They hurt reporting queries, and SQL Server handles wide tables well.

### 5.3 Party, pricing and credit

```mermaid
classDiagram
    class Party {
        <<abstract>>
        +Long id
        +String name
        +String panVat
        +String licenseNo
        +String phone
    }
    class Supplier {
        +int paymentTermDays
    }
    class Customer {
        +CustomerType type
        +Long priceListId
        +Money creditLimit
        +int creditDays
        +CreditPolicy onLimitBreach
    }
    class Salesperson {
        +Long userId
        +String route
    }
    class PriceList {
        +String name
        +LocalDate validFrom
    }
    class PriceListItem {
        +Long productId
        +Long packUnitId
        +Money rate
    }
    class Scheme {
        +SchemeType type
        +BigDecimal buyQty
        +BigDecimal freeQty
        +BigDecimal discountPct
        +LocalDate validTo
    }
    class CreditControl {
        <<service>>
        +check(customerId, newAmount) CreditDecision
    }
    class CreditPolicy {
        <<enumeration>>
        BLOCK
        WARN
        REQUIRE_APPROVAL
    }
    Party <|-- Supplier
    Party <|-- Customer
    Customer --> PriceList
    PriceList *-- PriceListItem
    Customer "*" --> "0..1" Salesperson
    Customer --> CreditPolicy
    CreditControl ..> Customer
```

`CreditPolicy` is per customer, with a company default. It lets questionnaire C-2 (block / warn / manager approval) be answered with a setting instead of code.

### 5.4 Hospital, patient and narcotics

```mermaid
classDiagram
    class Patient {
        +Long id
        +String hospitalPatientNo
        +String name
        +int ageYears
        +Sex sex
        +String phone
        +Source source
        +String externalId
    }
    class PatientLookup {
        <<interface>>
        +findByHospitalId(String) Optional~PatientSummary~
        +register(PatientInput) PatientSummary
    }
    class ManualPatientLookup
    class HisPatientLookup {
        <<Phase 2>>
    }
    class Prescription {
        +Long patientId
        +String doctorName
        +String doctorNmcNo
        +RxSource source
        +String externalId
        +String scanPath
        +RxStatus status
    }
    class PrescriptionItem {
        +Long productId
        +String dose
        +String frequency
        +int durationDays
        +BigDecimal prescribedQty
        +BigDecimal dispensedQty
    }
    class NarcoticRegisterEntry {
        +Long id
        +Long productId
        +Long batchId
        +Long locationId
        +RegisterAction action
        +BigDecimal qtyIn
        +BigDecimal qtyOut
        +BigDecimal runningBalance
        +Long patientId
        +Long ledgerEntryId
        +Long issuedBy
        +Long witnessedBy
        +Long authorizedBy
        +Instant at
    }
    class Source {
        <<enumeration>>
        MANUAL
        HIS
    }
    PatientLookup <|.. ManualPatientLookup
    PatientLookup <|.. HisPatientLookup
    Patient --> Source
    Prescription "*" --> "1" Patient
    Prescription *-- "1..*" PrescriptionItem
    NarcoticRegisterEntry "1" --> "1" StockLedgerEntry : reconciles to
    NarcoticRegisterEntry "*" --> "0..1" Patient
```

The narcotics register is a **separate append-only table**. Each row is written in the same transaction as its matching ledger row (Rev 2 §4.5). A nightly reconciliation job compares the running balances and raises an alert on any mismatch.

## 6. Core database ERD (SQL Server)

The first Flyway migration should create the stock spine: `product → pack_unit / batch → stock_ledger → stock_balance`. It should also include `patient.source/external_id` and the `audit_log`, because Rev 2 §4.6 says the seam columns must exist from the first migration. Money columns are `DECIMAL(18,2)`, quantities `DECIMAL(18,3)`, and every table carries `created_at/by` and `rowversion`.

### 6.1 Masters and stock spine

```mermaid
erDiagram
    company ||--o{ branch : has
    branch ||--o{ location : has
    branch ||--o{ counter : has
    company ||--o{ fiscal_year : has
    generic ||--o{ product : "is generic of"
    manufacturer ||--o{ product : makes
    product ||--|{ pack_unit : "sold in"
    product ||--o{ batch : "stocked as"
    batch ||--o{ stock_balance : "held at"
    location ||--o{ stock_balance : holds
    batch ||--o{ stock_ledger : moves
    location ||--o{ stock_ledger : "moves at"

    product {
        bigint id PK
        nvarchar code UK
        nvarchar brand_name
        bigint generic_id FK
        bigint manufacturer_id FK
        nvarchar dosage_form
        nvarchar strength
        nvarchar schedule_class
        bit is_narcotic
        bit is_cold_chain
        nvarchar tax_class
        nvarchar dda_reg_no
        bit is_active
    }
    pack_unit {
        bigint id PK
        bigint product_id FK
        nvarchar name
        tinyint level
        decimal factor_to_base
        nvarchar barcode UK
        bit is_sellable
    }
    batch {
        bigint id PK
        bigint product_id FK
        nvarchar batch_no
        date mfg_date
        date expiry_date
        decimal mrp
        decimal cost_price
        nvarchar status "AVAILABLE QUARANTINED RECALLED EXPIRED BLOCKED"
    }
    location {
        bigint id PK
        bigint branch_id FK
        nvarchar code
        nvarchar type
        bit allows_sale
    }
    stock_balance {
        bigint batch_id PK
        bigint location_id PK
        decimal qty_on_hand
        decimal qty_reserved
        rowversion rv
    }
    stock_ledger {
        bigint id PK
        bigint batch_id FK
        bigint location_id FK
        nvarchar movement_type
        decimal qty_in
        decimal qty_out
        decimal running_balance
        nvarchar doc_type
        bigint doc_id
        bigint doc_line_id
        datetime2 posted_at
        bigint posted_by FK
    }
```

Constraints and indexes to have from day one:

- `UNIQUE (product_id, batch_no, expiry_date)` on `batch`. The same batch number with a different expiry is a data-entry error, so block it.
- `CHECK (qty_on_hand >= 0)` on `stock_balance`, which is the last line of defence against negative stock.
- Index `stock_balance (location_id) INCLUDE (qty_on_hand)` joined with `batch (product_id, expiry_date)` for the FEFO query.
- `stock_ledger` is insert-only. The app login gets `INSERT, SELECT` but not `UPDATE/DELETE` (a `DENY` grant). Plan a clustered index on `(id)` plus a nonclustered one on `(batch_id, location_id, id)`.

### 6.2 Documents, parties and accounting

```mermaid
erDiagram
    customer ||--o{ sales_invoice : buys
    salesperson ||--o{ sales_invoice : books
    sales_invoice ||--|{ sales_line : contains
    sales_line }o--|| batch : "issues from"
    sales_invoice ||--o| delivery_challan : "shipped by"
    sales_invoice ||--o{ payment : "paid by"
    customer ||--o{ collection : pays
    collection ||--|{ collection_allocation : settles
    collection_allocation }o--|| sales_invoice : against
    supplier ||--o{ purchase_order : receives
    purchase_order ||--o{ grn : "fulfilled by"
    grn ||--|{ grn_line : contains
    grn_line }o--|| batch : creates
    counter ||--o{ counter_session : opens
    counter_session ||--o{ sales_invoice : "retail sales in"
    sales_invoice ||--o{ return_note : "returned by"
    voucher ||--|{ voucher_line : contains
    voucher_line }o--|| account : posts
    price_list ||--|{ price_list_item : contains
    customer }o--o| price_list : uses

    sales_invoice {
        bigint id PK
        nvarchar doc_no UK
        bigint branch_id FK
        bigint fiscal_year_id FK
        nvarchar channel "WHOLESALE RETAIL HOSPITAL_PUBLIC"
        bigint customer_id FK
        bigint counter_session_id FK
        bigint salesperson_id FK
        date doc_date_ad
        char doc_date_bs
        nvarchar status
        nvarchar idempotency_key UK
        decimal taxable_amount
        decimal vat_amount
        decimal grand_total
        bigint reversal_of_id FK
        int print_count
        rowversion rv
    }
    customer {
        bigint id PK
        nvarchar name
        nvarchar pan_vat
        nvarchar type "PHARMACY HOSPITAL CLINIC WALKIN"
        decimal credit_limit
        int credit_days
        nvarchar on_limit_breach "BLOCK WARN REQUIRE_APPROVAL"
    }
    voucher {
        bigint id PK
        nvarchar doc_no UK
        nvarchar type "RECEIPT PAYMENT JOURNAL SALES PURCHASE"
        nvarchar source_doc_type
        bigint source_doc_id
        nvarchar status
    }
    voucher_line {
        bigint id PK
        bigint voucher_id FK
        bigint account_id FK
        bigint party_id
        decimal debit
        decimal credit
    }
```

### 6.3 Hospital, patient, compliance and platform

```mermaid
erDiagram
    patient ||--o{ prescription : has
    prescription ||--|{ prescription_item : lists
    prescription ||--o{ dispense : "filled by"
    dispense ||--|{ dispense_line : contains
    dispense_line }o--|| batch : "issues from"
    location ||--o{ ward_indent : raises
    ward_indent ||--|{ indent_line : requests
    ward_indent ||--o{ indent_issue : "issued by"
    indent_issue ||--|{ indent_issue_line : contains
    indent_issue_line }o--|| batch : "issues from"
    stock_ledger ||--o| narcotic_register : "mirrored in"
    app_user ||--o{ user_role_scope : has
    role ||--o{ user_role_scope : grants
    role ||--|{ role_permission : includes

    patient {
        bigint id PK
        nvarchar hospital_patient_no
        nvarchar name
        smallint age_years
        char sex
        nvarchar phone
        nvarchar source "MANUAL HIS"
        nvarchar external_id
    }
    prescription {
        bigint id PK
        bigint patient_id FK
        nvarchar doctor_name
        nvarchar doctor_nmc_no
        nvarchar status
        nvarchar source "MANUAL HIS"
        nvarchar external_id
        nvarchar scan_path
    }
    narcotic_register {
        bigint id PK
        bigint product_id FK
        bigint batch_id FK
        bigint location_id FK
        bigint ledger_entry_id FK
        nvarchar action
        decimal qty_in
        decimal qty_out
        decimal running_balance
        bigint patient_id FK
        bigint issued_by FK
        bigint witnessed_by FK
        bigint authorized_by FK
        datetime2 at
    }
    user_role_scope {
        bigint user_id FK
        bigint role_id FK
        nvarchar scope_type "COMPANY BRANCH LOCATION COUNTER DEPARTMENT"
        bigint scope_id
    }
    audit_log {
        bigint id PK
        datetime2 at
        bigint actor_id
        nvarchar action
        nvarchar entity_type
        bigint entity_id
        nvarchar reason
        nvarchar correlation_id
        nvarchar before_json
        nvarchar after_json
        nvarchar ip
    }
    outbox_event {
        bigint id PK
        nvarchar aggregate_type
        bigint aggregate_id
        nvarchar event_type
        nvarchar payload_json
        datetime2 created_at
        datetime2 published_at
        int attempts
    }
    doc_series {
        bigint branch_id PK
        bigint fiscal_year_id PK
        nvarchar doc_type PK
        nvarchar prefix
        bigint next_no
    }
```

`doc_series` hands out numbers with `UPDATE ... OUTPUT inserted.next_no` under `UPDLOCK`, inside the posting transaction. Design for gap-free invoice numbers per fiscal year: cancelled invoices keep their number with status CANCELLED and are never deleted. Confirm the exact IRD rule in writing (questionnaire F-1).

## 7. Sequence diagrams for key transactions

Every posting follows the same pattern: check the idempotency key, lock the balance rows, validate, append ledger rows, update balances, write the outbox, then commit, all in **one SQL Server transaction**. Accounting is posted from the outbox after commit, so a slow GL post never blocks the counter.

### 7.1 Goods receipt (GRN) posting

```mermaid
sequenceDiagram
    autonumber
    actor ST as Store In-charge
    participant UI as React UI
    participant GRN as procurement.GrnService
    participant INV as inventory.StockService
    participant DB as SQL Server
    participant OB as Outbox relay
    participant AC as accounting

    ST->>UI: Enter supplier bill, lines (batch, expiry, MRP, free qty)
    UI->>GRN: POST /grns/{id}/post (Idempotency-Key)
    GRN->>DB: BEGIN TRAN, check idempotency_key
    GRN->>GRN: validate vs PO qty/rate, expiry > today + min shelf life
    loop each line
        GRN->>INV: receive(line)
        INV->>DB: find or create batch (product, batch_no, expiry)
        INV->>DB: INSERT stock_ledger (qty_in = paid + free)
        INV->>DB: UPSERT stock_balance (UPDLOCK)
        alt product.is_narcotic
            INV->>DB: INSERT narcotic_register (RECEIVED)
        end
    end
    GRN->>DB: UPDATE grn status = POSTED, doc_no from doc_series
    GRN->>DB: INSERT outbox_event GrnPosted
    GRN->>DB: INSERT audit_log
    GRN->>DB: COMMIT
    GRN-->>UI: 200 POSTED + doc_no
    OB->>DB: poll unpublished events
    OB->>AC: GrnPosted
    AC->>DB: Purchase voucher (Dr Inventory, Dr VAT input / Cr Supplier)
```

### 7.2 Retail POS sale with FEFO

```mermaid
sequenceDiagram
    autonumber
    actor CA as Cashier
    participant UI as POS screen
    participant POS as pos.RetailSaleService
    participant PR as pricing
    participant FE as inventory.FefoAllocator
    participant INV as inventory.StockService
    participant DB as SQL Server

    CA->>UI: Scan barcode / search medicine
    UI->>FE: GET /stock/suggest?product&location&qty
    FE->>DB: SELECT sellable batches ORDER BY expiry ASC
    FE-->>UI: suggested batch(es), near-expiry flag
    CA->>UI: Confirm qty + unit (box/strip/tab), add lines
    opt Rx-only or narcotic item
        UI-->>CA: Require prescription / pharmacist verification
    end
    CA->>UI: Take payment (cash / QR / card / split)
    UI->>POS: POST /pos/sales (Idempotency-Key = client UUID)
    POS->>DB: BEGIN TRAN, idempotency check, session OPEN?
    POS->>PR: price + VAT per line
    POS->>FE: allocate(product, location, baseQty)
    FE->>DB: SELECT ... WITH (UPDLOCK, ROWLOCK) sellable, FEFO order
    alt insufficient sellable stock
        POS->>DB: ROLLBACK
        POS-->>UI: 409 STOCK_UNAVAILABLE (with available qty)
    else ok
        POS->>INV: issue(allocations, DocRef)
        INV->>DB: INSERT stock_ledger rows, UPDATE stock_balance
        POS->>DB: INSERT sales_invoice + lines + payments, doc_no
        POS->>DB: INSERT outbox SaleInvoicePosted, audit_log
        POS->>DB: COMMIT
        POS-->>UI: 201 invoice
        UI->>UI: Print bill (thermal), print_count++
    end
```

A double click or a network retry sends the same `Idempotency-Key`. The server returns the original invoice instead of posting it twice (Rev 2 §4.5, §10.1).

### 7.3 Wholesale invoice with credit control

```mermaid
sequenceDiagram
    autonumber
    actor SP as Salesperson / Sales desk
    participant DI as distribution.InvoiceService
    participant PR as pricing
    participant CC as accounting.CreditControl
    actor MG as Sales Manager
    participant INV as inventory
    participant DB as SQL Server

    SP->>DI: Create order for customer (lines)
    DI->>PR: customer price list + schemes (free qty, % discount)
    PR-->>DI: priced lines
    SP->>DI: Submit invoice
    DI->>CC: check(customer, outstanding + invoice total, overdue days)
    alt within limit
        CC-->>DI: OK
    else breach and policy = BLOCK
        CC-->>DI: REJECT
        DI-->>SP: Cannot invoice - limit exceeded
    else breach and policy = WARN
        CC-->>DI: WARN
        DI-->>SP: Warning shown, user confirms (audited)
    else breach and policy = REQUIRE_APPROVAL
        CC-->>DI: NEEDS_APPROVAL
        DI->>DB: status = PENDING_APPROVAL
        DI-->>MG: notification
        MG->>DI: approve(reason)
    end
    DI->>INV: allocate FEFO + issue (same TX as posting)
    DI->>DB: POST invoice, create delivery_challan (if separate)
    DI->>DB: outbox SaleInvoicePosted (Dr Customer / Cr Sales, VAT)
```

### 7.4 Ward indent → issue → narcotics register (hospital profile)

```mermaid
sequenceDiagram
    autonumber
    actor NU as Ward Nurse
    participant HO as hospital.IndentService
    actor PH as Pharmacist
    actor WI as Witness / Authorizer
    participant INV as inventory
    participant PL as patient.PatientLookup
    participant DB as SQL Server

    NU->>HO: Raise indent (ward location, items, optional patient no.)
    opt patient-specific
        HO->>PL: findByHospitalId(no)
        PL-->>HO: patient (MANUAL source today)
    end
    HO->>DB: indent SUBMITTED
    PH->>HO: Review, approve qty per line (may reduce)
    PH->>HO: Issue against indent
    HO->>INV: allocate FEFO from MAIN_STORE
    alt contains narcotic line
        HO-->>PH: require witness + authorizer
        WI->>HO: confirm (second login / PIN)
    end
    HO->>INV: transfer MAIN_STORE -> IPD_WARD (or issue-to-patient)
    INV->>DB: ledger OUT main + IN ward (same TX)
    INV->>DB: narcotic_register rows linked to ledger_entry_id
    HO->>DB: indent_issue POSTED, indent PARTIALLY_ISSUED or ISSUED
    HO-->>NU: Dispense slip printed for billing desk
```

The questionnaire decides whether ward stock is a **transfer to a ward location** (the ward keeps a sub-store) or an **issue-to-patient** (consumed at once). Both use the same engine and differ only in movement type (B-5, B-6).

### 7.5 Return / reversal (no silent edits)

```mermaid
sequenceDiagram
    autonumber
    actor US as Counter / Sales user
    participant RT as returns.ReturnService
    actor MG as Approver
    participant INV as inventory
    participant DB as SQL Server

    US->>RT: Return against invoice X (lines, qty, reason)
    RT->>DB: validate qty <= sold - already returned, within return window
    alt needs approval (value, narcotic, expired)
        RT-->>MG: approval request
        MG->>RT: approve
    end
    RT->>RT: decide stock destination per line
    alt resaleable
        RT->>INV: IN to original location (same batch)
    else damaged / expired / recalled
        RT->>INV: IN to QUARANTINE location
    end
    RT->>DB: return_note POSTED, credit note number
    RT->>DB: outbox ReturnPosted (reverse revenue, VAT, refund or AR credit)
    Note over RT,DB: Original invoice stays POSTED. Full cancellation = reversal document with reversal_of_id
```

## 8. State machines

One rule holds for every document: **once POSTED, it changes only through a new document** (reversal, return, credit/debit note). DRAFT and SUBMITTED documents can be edited or cancelled freely, and they never touch stock or the GL. Each machine below is enforced in the domain entity (`transitionTo(...)` throws `IllegalStateTransition`) and covered by unit tests. Spring Statemachine is not required.

### 8.1 Generic business-document lifecycle (base for all)

```mermaid
stateDiagram-v2
    [*] --> DRAFT : create
    DRAFT --> DRAFT : edit lines
    DRAFT --> SUBMITTED : submit
    DRAFT --> CANCELLED : discard
    SUBMITTED --> DRAFT : send back
    SUBMITTED --> APPROVED : approve (if approval rule)
    SUBMITTED --> POSTED : post (no approval rule)
    APPROVED --> POSTED : post
    APPROVED --> CANCELLED : cancel before post
    POSTED --> REVERSED : reversal doc posted
    CANCELLED --> [*]
    REVERSED --> [*]
    POSTED --> [*]
    note right of POSTED
        Stock ledger + outbox written here only.
        Number allocated from doc_series here.
    end note
```

### 8.2 Purchase order

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> PENDING_APPROVAL : submit
    PENDING_APPROVAL --> DRAFT : reject with reason
    PENDING_APPROVAL --> APPROVED : approve (value threshold)
    APPROVED --> SENT : send to supplier
    SENT --> PARTIALLY_RECEIVED : GRN posted, qty short
    PARTIALLY_RECEIVED --> PARTIALLY_RECEIVED : another GRN
    SENT --> RECEIVED : GRN covers all lines
    PARTIALLY_RECEIVED --> RECEIVED : remaining received
    PARTIALLY_RECEIVED --> CLOSED : short-close balance
    APPROVED --> CANCELLED : cancel
    SENT --> CANCELLED : cancel (no GRN yet)
    RECEIVED --> CLOSED : invoice matched
    CLOSED --> [*]
    CANCELLED --> [*]
```

### 8.3 Goods receipt (GRN)

```mermaid
stateDiagram-v2
    [*] --> DRAFT : receive goods
    DRAFT --> PENDING_QC : submit (cold chain or QC rule)
    DRAFT --> POSTED : post
    PENDING_QC --> POSTED : QC pass
    PENDING_QC --> POSTED_TO_QUARANTINE : QC fail lines
    POSTED_TO_QUARANTINE --> POSTED : remaining lines accepted
    DRAFT --> CANCELLED : discard
    POSTED --> REVERSED : GRN reversal (only if stock untouched)
    POSTED --> [*]
    REVERSED --> [*]
    CANCELLED --> [*]
```

A GRN can be reversed only while its batch quantity is still entirely on hand. Once any of it has been sold, use a **purchase return** instead.

### 8.4 Batch status (drives FEFO eligibility)

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE : created by GRN / opening stock
    AVAILABLE --> NEAR_EXPIRY : nightly job, expiry within N months
    NEAR_EXPIRY --> EXPIRED : nightly job, expiry date passed
    AVAILABLE --> QUARANTINED : QC fail / damage / manual hold
    NEAR_EXPIRY --> QUARANTINED : manual hold
    QUARANTINED --> AVAILABLE : release (approval)
    AVAILABLE --> RECALLED : recall notice
    NEAR_EXPIRY --> RECALLED : recall notice
    QUARANTINED --> RECALLED : recall notice
    RECALLED --> RETURNED_TO_SUPPLIER : supplier return
    EXPIRED --> RETURNED_TO_SUPPLIER : expiry return
    RECALLED --> DISPOSED : disposal record
    EXPIRED --> DISPOSED : disposal record
    RETURNED_TO_SUPPLIER --> [*]
    DISPOSED --> [*]
    note right of NEAR_EXPIRY
        Still sellable, flagged in POS.
        N = 3, 6 or 9 months (questionnaire B-3)
    end note
```

| Status | FEFO allocates? | Sale / issue allowed | Transfer allowed |
| --- | --- | --- | --- |
| AVAILABLE | Yes | Yes | Yes |
| NEAR\_EXPIRY | Yes, first, since it expires soonest | Yes, with warning | Yes |
| QUARANTINED | No | No | Only to QUARANTINE/DISPOSAL |
| RECALLED | No | No | Only to supplier return / disposal |
| EXPIRED | No | No | Only to supplier return / disposal |

NEAR\_EXPIRY is a computed flag (`expiry_date - today <= N`), not a stored status. The diagram shows it as a state for readability. Only QUARANTINED, RECALLED, EXPIRED and BLOCKED are persisted, so a changed N setting needs no data fix.

### 8.5 Sales invoice (wholesale + retail)

```mermaid
stateDiagram-v2
    [*] --> DRAFT : order / cart
    DRAFT --> CREDIT_CHECK : submit (credit sale)
    DRAFT --> POSTED : post (cash / retail, payment complete)
    CREDIT_CHECK --> POSTED : within limit or WARN accepted
    CREDIT_CHECK --> PENDING_APPROVAL : breach, policy REQUIRE_APPROVAL
    CREDIT_CHECK --> DRAFT : breach, policy BLOCK
    PENDING_APPROVAL --> POSTED : manager approves
    PENDING_APPROVAL --> DRAFT : manager rejects
    DRAFT --> CANCELLED : discard
    state POSTED {
        [*] --> UNPAID
        UNPAID --> PARTIALLY_PAID : collection allocated
        PARTIALLY_PAID --> PAID : fully settled
        UNPAID --> PAID : fully settled
        UNPAID --> OVERDUE : due date passed
        PARTIALLY_PAID --> OVERDUE : due date passed
        OVERDUE --> PAID : settled
    }
    POSTED --> PARTIALLY_RETURNED : return note posted
    POSTED --> VOIDED : same-day void with reversal doc (approval)
    PARTIALLY_RETURNED --> FULLY_RETURNED : remaining returned
    VOIDED --> [*]
    FULLY_RETURNED --> [*]
    CANCELLED --> [*]
```

Payment state (UNPAID → PAID) is a **separate dimension** from document state. Store it as `payment_status` and derive it from collection allocations, never from manual edits.

### 8.6 Delivery challan / dispatch (distribution)

```mermaid
stateDiagram-v2
    [*] --> PREPARED : invoice posted / challan created
    PREPARED --> PICKED : picked from warehouse
    PICKED --> DISPATCHED : handed to delivery person
    DISPATCHED --> DELIVERED : customer acknowledges
    DISPATCHED --> PARTIALLY_DELIVERED : some lines refused
    PARTIALLY_DELIVERED --> DELIVERED : return note for refused lines
    DISPATCHED --> RETURNED : customer refuses all
    RETURNED --> [*]
    DELIVERED --> [*]
```

If the challan comes *before* the invoice (goods sent first, billed later, per questionnaire C-4), the challan moves stock to a `IN_TRANSIT` location, and the invoice later converts it. Decide this before building the distribution module.

### 8.7 POS counter session and cash closing

```mermaid
stateDiagram-v2
    [*] --> OPEN : cashier opens with opening float
    OPEN --> OPEN : sales, refunds, cash in/out
    OPEN --> CLOSING : cashier starts close
    CLOSING --> CLOSED : declared cash = expected
    CLOSING --> CLOSED_WITH_VARIANCE : declared differs
    CLOSED_WITH_VARIANCE --> VERIFIED : supervisor reviews, reason recorded
    CLOSED --> VERIFIED : supervisor verifies
    VERIFIED --> [*]
    note right of OPEN
        One OPEN session per user per counter.
        No sale without an OPEN session.
    end note
```

### 8.8 Ward indent (hospital profile)

```mermaid
stateDiagram-v2
    [*] --> DRAFT : nurse creates
    DRAFT --> SUBMITTED : submit
    DRAFT --> CANCELLED : discard
    SUBMITTED --> APPROVED : pharmacist / HOD approves qty
    SUBMITTED --> REJECTED : reject with reason
    APPROVED --> PARTIALLY_ISSUED : issue, short stock
    APPROVED --> ISSUED : issue all approved qty
    PARTIALLY_ISSUED --> ISSUED : balance issued
    PARTIALLY_ISSUED --> CLOSED : short-close balance
    ISSUED --> RECEIVED : ward acknowledges receipt
    RECEIVED --> CLOSED
    SUBMITTED --> CANCELLED : ward withdraws
    REJECTED --> [*]
    CANCELLED --> [*]
    CLOSED --> [*]
    note right of APPROVED
        STAT / emergency priority may
        skip approval (config, audited)
    end note
```

### 8.9 Prescription and dispensing

```mermaid
stateDiagram-v2
    [*] --> RECEIVED : register Rx (manual / scan / HIS later)
    RECEIVED --> VERIFIED : pharmacist verifies
    RECEIVED --> ON_HOLD : query to doctor
    ON_HOLD --> VERIFIED : clarified
    ON_HOLD --> REJECTED : invalid
    VERIFIED --> PARTIALLY_DISPENSED : dispense, some qty pending
    VERIFIED --> DISPENSED : all items fully dispensed
    PARTIALLY_DISPENSED --> DISPENSED : remaining dispensed
    PARTIALLY_DISPENSED --> EXPIRED : validity window passed
    VERIFIED --> EXPIRED : not collected in time
    DISPENSED --> [*]
    REJECTED --> [*]
    EXPIRED --> [*]
```

### 8.10 Return note and recall

```mermaid
stateDiagram-v2
    state ReturnNote {
        [*] --> R_DRAFT
        R_DRAFT --> R_PENDING_APPROVAL : submit (rule hit)
        R_DRAFT --> R_POSTED : post (no rule)
        R_PENDING_APPROVAL --> R_POSTED : approve
        R_PENDING_APPROVAL --> R_REJECTED : reject
        R_POSTED --> R_SETTLED : refund paid / credit note applied
        R_SETTLED --> [*]
        R_REJECTED --> [*]
    }
    state Recall {
        [*] --> RC_ANNOUNCED : recall notice logged (DDA / maker)
        RC_ANNOUNCED --> RC_LOCATING : batches blocked everywhere
        RC_LOCATING --> RC_COLLECTING : customers who bought batch notified
        RC_COLLECTING --> RC_RETURNED : stock returned to supplier
        RC_COLLECTING --> RC_DISPOSED : destroyed with record
        RC_RETURNED --> RC_CLOSED
        RC_DISPOSED --> RC_CLOSED
        RC_CLOSED --> [*]
    }
```

The recall flow uses the sales ledger in reverse: `batch → sales_line → customer` gives the list of everyone who bought the recalled batch in seconds. This is the main traceability payoff of batch-level selling.

### 8.11 Physical stock count

```mermaid
stateDiagram-v2
    [*] --> PLANNED : choose location / category
    PLANNED --> FROZEN : snapshot system qty, block moves (optional)
    FROZEN --> COUNTING : counters enter qty per batch
    COUNTING --> REVIEW : count submitted, variances computed
    REVIEW --> COUNTING : recount lines
    REVIEW --> APPROVED : manager approves variances
    APPROVED --> POSTED : adjustment doc posts ledger diffs
    PLANNED --> CANCELLED
    POSTED --> [*]
    CANCELLED --> [*]
```

For narcotics, a count variance also writes a `narcotic_register` row with action `COUNT_ADJUSTMENT` and requires an authorizer.

## 9. Cross-cutting concerns

These mechanisms belong in Week 2's foundation, before any feature screen, because each one is painful to retrofit.

### 9.1 Authorization: permission + scope

```mermaid
flowchart LR
    REQ[Request + JWT / session] --> AUTHN[Spring Security<br/>authenticate, MFA for privileged]
    AUTHN --> PERM{"has permission?<br/>e.g. pos.sale.create"}
    PERM -- no --> D403[403]
    PERM -- yes --> SCOPE{"scope covers target?<br/>branch / location / counter / department"}
    SCOPE -- no --> D403
    SCOPE -- yes --> SVC[Service method]
    SVC --> AUD[audit_log on sensitive actions]
```

- Use permissions (`inventory.adjust.approve`), not role names, in code. Roles are just data bundles of permissions.
- Scope is checked on the **server** from `user_role_scope`. Every repository query for scoped data takes the user's allowed `branch_ids/location_ids`, which closes off IDOR (Rev 2 §6.1).
- Approval actions (credit override, return approval, quarantine release, narcotic witness) need a **second user**, never the requester (four-eyes rule).

### 9.2 Mechanism checklist

| Concern | Decision | Where |
| --- | --- | --- |
| Idempotency | `Idempotency-Key` header, client UUID per submit. A unique index on `(doc_type, idempotency_key)`, and a replay returns the original response | All POST /post endpoints |
| Concurrency | `UPDLOCK, ROWLOCK` on `stock_balance` rows during allocation; `rowversion` optimistic lock for document edits (409 on conflict) | inventory, all documents |
| Atomic posting | One `@Transactional` boundary per post: ledger + balance + document + narcotic row + outbox | Application services |
| Outbox | `outbox_event` written in the TX; relay polls every few seconds with ShedLock, and handlers are idempotent | platform.outbox → accounting, alerts |
| Audit | AOP + explicit calls write actor, action, entity, reason, correlation ID, before/after JSON. The table is insert-only and readable by the auditor role only | platform.audit |
| Numbering | `doc_series` per branch × FY × doc type, allocated at POST only | platform.numbering |
| Dates | Store `DATE`/`DATETIME2` in AD, Asia/Kathmandu (+05:45). Convert to BS in the `calendar` module with a validated lookup table (no naive formula), and store `doc_date_bs` for printing/search. FY follows the BS calendar (Shrawan–Asar) | platform.calendar |
| Money / qty | `BigDecimal` with value objects `Money`, `Qty`. Rounding is applied at line level, then document level, and VAT % is configurable | shared kernel |
| Errors | RFC 7807 `ProblemDetail` with stable codes (`STOCK_UNAVAILABLE`, `CREDIT_LIMIT`, `BATCH_EXPIRED`) | web layer |
| i18n | Nepali/English labels in the SPA. Product names stay as entered, and print templates come per language (questionnaire E-3) | frontend |
| Printing | Server renders A4/A5 PDFs (JasperReports or OpenPDF); thermal printing via browser print CSS or a small print agent | reporting |
| Observability | Spring Actuator, structured JSON logs with correlation ID, health endpoint, plus a slow-query log on SQL Server | platform |

> **As built (Step 7, 2026-12-03)** — where the implementation differs from the table above, the code guide and ADR-018 win:
> - **Audit:** explicit calls only (no AOP), through `shared.audit.AuditLog`; `record` joins the transaction, `recordIndependently`
>   commits on its own. Readable via `GET /api/v1/audit` with `platform.audit.read` (SYSTEM_ADMIN, OWNER; GLOBAL). Correlation ID
>   is on audit rows; logs and problem responses don't carry it yet (F6).
> - **Dates:** instants are stored in **UTC** (`DATETIME2(3)`, `SYSUTCDATETIME()`), not in Nepal time; business dates are computed
>   in `Asia/Kathmandu`. BS conversion uses the validated `bs_calendar_year` table (team adbs data, status per year).
> - **Settings:** global, defaults in code (`SettingKey`), only changes stored (ADR-018 amends ADR-013).
> - **Packages:** contracts in `shared.settings` / `shared.audit` / `shared.calendar`; implementations in `platform.internal`.
>   Identity is its own module (`np.pharmaplus.identity`), not part of `platform`.
> - **Numbering (`doc_series`):** Step 7, File 6. Outbox: not built yet.
| Backups | Full nightly + log backups every 15–60 min (Standard), or full + diff (Express via Task Scheduler). Restore drill before go-live | ops runbook |
| Data protection | Patient fields restricted by permission, TLS everywhere, encrypted backups, retention per questionnaire G-3 | patient, ops |

### 9.3 Posting engine template (every module reuses it)

```java
@Transactional
public PostResult post(Long docId, String idempotencyKey) {
    var replay = idempotency.find(DocType.SALE, idempotencyKey);
    if (replay.isPresent()) return replay.get();

    var doc = repo.lockById(docId);           // rowversion checked
    doc.assertCanTransition(POSTED);
    var allocations = fefo.allocate(doc.lines(), doc.locationId()); // UPDLOCK
    stock.issue(allocations, doc.ref());      // ledger + balance (+ narcotic row)
    doc.markPosted(numbering.next(doc), clock.now(), currentUser());
    outbox.publish(new SaleInvoicePosted(doc.id()));
    audit.record("SALE_POSTED", doc.ref());
    return idempotency.save(idempotencyKey, PostResult.of(doc));
}
```

## 10. Open decisions and ADR backlog

The architecture above holds whatever the answers are. The questionnaire answers mostly flip **configuration**, and only five of them (in bold below) change the **schema** or the build order. Those five need answers first. IDs refer to the questionnaire (section letter + question number).

### 10.1 Questionnaire answers → design impact

| Q | Question | Impact if answered… | Kind of change |
| --- | --- | --- | --- |
| A-1 | Which business first? | Sets which profile ships in the first slice (Option B, Rev 2 §7.2) | **Build order** |
| A-5 | Cloud or on-prem? | On-prem + Windows means a Windows-service packaging and Task Scheduler backups | Deployment |
| A-6 / H-1 | SQL Server licence, OS | Express means the 10 GB cap, so files stay out and archiving is planned. Standard enables Agent + log backups | Infra |
| A-7 | Pharmacy standalone first? | Yes means ManualPatientLookup only. No means the HIS contract is needed before the hospital slice | **Scope** |
| B-3 | Near-expiry months | Setting `inventory.nearExpiryMonths` | Config |
| B-4 | Box / strip / tablet | All three means the 3-level `pack_unit` used everywhere. Box-only still uses the same model with one level | None (model already supports it) |
| B-5 / B-6 | Who receives, paper used | Ward sub-stores (transfer) vs issue-to-patient (consume) | **Movement types** |
| C-1 | Price list / schemes | Enables `price_list`, `scheme` tables and the scheme engine | Feature flag |
| C-2 | Credit breach | `CreditPolicy` default | Config |
| C-4 | Bill + challan | Challan before invoice means an `IN_TRANSIT` location + conversion flow | **Schema / flow** |
| D-1 | GRN fields | Mandatory-field rules on GRN | Config |
| D-2 | Warehouses / branches | Seed data only, since the multi-location model already exists | Data |
| D-3 | Opening stock | Opening-stock import tool (Excel → `OPENING` movement) becomes a Week 1–2 task | Plan |
| D-4 / E-1 | Barcodes, concurrent counters | Barcode-first POS UX; concurrency test target (e.g. N counters on one batch) | UX / test |
| E-3 | Language | Nepali, English or both in the SPA and on print templates | i18n |
| F-1 | IRD-approved billing | Yes means certified invoice format, gap-free numbering, CBMS sync adapter, cancellation rules | **Compliance** |
| F-2 | Accounting depth | Full GL here vs sales/purchase/AR/AP only vs Tally export adapter | Module scope |
| F-3 | Hospital billing handoff | Printed slip (MVP), phone, or a future API | Integration |
| G-1 | Narcotics register format | Exact columns and report layout for `narcotic_register` | Schema detail |
| G-2 / G-3 | Licence numbers, retention | Print template fields; archive and purge policy | Config / ops |
| H-2 | Backups today | Backup runbook priority | Ops |
| H-3 | Old data | Migration tool scope and years of history | Plan |
| H-4 | Patient number format | `hospital_patient_no` validation + uniqueness rule | Schema detail |
| I-1 | Volumes | Confirms Express vs Standard, index and archiving plan | Infra |

### 10.2 ADRs to write in Week 1

- [ ] ADR-001 Modular monolith with Spring Modulith boundary tests
- [ ] ADR-002 Batch × location append-only stock ledger, with `stock_balance` as a rebuildable projection
- [ ] ADR-003 Base-unit quantity storage + pack-unit conversion
- [ ] ADR-004 Posting engine: one transaction + idempotency key + transactional outbox for accounting
- [ ] ADR-005 One table per document type with `@MappedSuperclass` (no JPA inheritance joins)
- [ ] ADR-006 Permission + scope authorization model, four-eyes approvals
- [ ] ADR-007 PatientLookup seam with `source` + `external_id` on patient, prescription and dispense
- [ ] ADR-008 AD storage, BS presentation, BS fiscal year, Asia/Kathmandu timezone
- [ ] ADR-009 SQL Server edition + backup strategy (after A-6 / I-1)
- [ ] ADR-010 Delivery option A / B / C for solo delivery (after the Week 1 estimate)

### 10.3 Build order mapped to these diagrams

1. **Foundation:** identity, scopes, audit, numbering, calendar, outbox (§9)
2. **Masters:** organization, product + pack units, party (§5.1, §5.3, §6.1)
3. **Stock engine:** batch, ledger, balance, FEFO, transfer, adjustment, count, plus the opening-stock import (§5.1, §8.4, §8.11)
4. **Procurement:** PO, GRN, purchase return (§7.1, §8.2, §8.3)
5. **Distribution:** pricing, credit, invoice, challan, collection (§7.3, §8.5, §8.6)
6. **Retail POS:** session, sale, refund, cash close (§7.2, §8.7)
7. **Prescription + hospital:** Rx, dispense, indent, narcotics (§7.4, §8.8, §8.9)
8. **Returns/recall, accounting, tax reports** (§7.5, §8.10)

The Mermaid source in this doc can be copied as-is into `/docs/architecture/*.md` in the repo, where GitHub and GitLab render it natively.

## Tech stack conformance (client specification)
| Requirement | How PharmaPlus meets it | Where |
| --- | --- | --- |
| Java 21 LTS | Java 21 | `backend/pom.xml` |
| Spring Boot (Java 21 compatible) | Spring Boot 4.1 | `backend/pom.xml` |
| Spring Data JPA / Hibernate; JDBC for optimised queries | JPA for aggregates; JdbcTemplate/native SQL for hot paths | repositories, `JdbcOrganizationHierarchy`, lockout SQL |
| Microsoft SQL Server | SQL Server 2022 (Express to start; Standard for larger customers, archive DB F22) | `docker-compose.yml`, ADR-012 |
| React + TypeScript | Vite + React + TypeScript | `frontend/` |
| Material UI or Ant Design | Ant Design | `frontend/src/theme.ts` |
| REST with OpenAPI/Swagger | springdoc-openapi; enabled in local/dev only | `OpenApiConfig` |
| Spring Security; OAuth 2.0/JWT or secure sessions | Secure server-side sessions for the browser (ADR-011); OAuth 2.0 client credentials planned for machine clients (F21) | `identity` module |
| Flyway or Liquibase | Flyway, SQL-first | `db/migration` |
| Maven or Gradle; pin and review dependencies | Maven + Boot BOM + lock file; Dependabot and CI review | `pom.xml`, `package-lock.json`, `.github/` (Step 5, File 4) |
| Redis, scheduling/queues as needed | Not needed yet (sessions in SQL Server); decided per need in the platform step | ADR-011 |
| JUnit 5, Mockito, Spring Boot Test, Testcontainers | All in use | `backend/src/test` |
| Docker, Nginx reverse proxy; Windows/Linux hosting | Docker images + Nginx serving SPA and `/api` same-origin; app officially on Linux + Docker, SQL Server on either (to confirm with client) | Step 5, File 10 |
| Git with protected branches and reviewed merges | GitHub branch protection + PRs with required CI | Step 5, File 4 |