# Organization module

Company → branch → location. Package: `np.pharmaplus.organization`.
Every stock movement, document and permission scope will reference these tables.

---

## `V002__organization.sql`
**Path:** `backend/src/main/resources/db/migration/V002__organization.sql`
**Added in:** Step 3

### What it does
Creates `company`, `branch` and `location`, with named constraints, format checks and
`DENY DELETE` for the runtime role.

### Rules the database enforces
| Rule | Constraint |
| --- | --- |
| Company code unique (case-insensitive), 2–20 chars, `A-Z 0-9 _ -` | `uq_company_code`, `ck_company_code` |
| PAN exactly 9 digits, unique | `ck_company_pan_vat_no`, `uq_company_pan_vat_no` |
| Branch code unique within its company | `uq_branch_company_code` |
| Location code unique within its branch | `uq_location_branch_code` |
| Location type from a fixed list | `ck_location_type` |
| Quarantine / disposal / in-transit locations can never allow sale | `ck_location_no_sale_from_blocked` |
| No deletes by the app; deactivate instead | `DENY DELETE ... TO pp_runtime` |
| No cascades | FKs default to `NO ACTION` |

### Before you change it
- [ ] **It's applied: never edit this file.** Add `V00n__...sql` for changes.
- [ ] **New location type** = new migration that drops and re-creates `ck_location_type`
      **and** the same value added to the Java `LocationType` enum (File 2). Both, same commit.
- [ ] **Never remove a `DENY DELETE`.** Documents reference these rows.
- [ ] **New FK column** → make sure some index starts with it.

### Decisions and open questions
- PAN = 9 digits, also used as VAT number. **Confirm with the accountant** (questionnaire F-1, G-2).
- Branch carries its own DDA licence number (each pharmacy premises is licensed separately). Confirm (G-2).
- Counters (POS tills) and hospital departments are not here: counters come with POS; departments are
  modelled as location types (OPD, IPD_WARD, ER, OT).

---

## `LocationType`
**Path:**backend/src/main/java/np/pharmaplus/organization/api/LocationType.java` (public contract: other modules and DTOs use it) ``
**Added in:** Step 3

Enum of location kinds, stored as text (`@Enumerated(EnumType.STRING)`). `canAllowSale()` mirrors
`ck_location_no_sale_from_blocked`.

**Before you change it:** a new value needs a migration that re-creates `ck_location_type` in the
same commit. Never reorder-dependent logic, never `EnumType.ORDINAL`.

---

## `Company`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/Company.java`
**Added in:** Step 3

### What it does
JPA entity for `dbo.company`: the legal entity that issues invoices.

### Rules it guarantees
- Created only through `new Company(code, name, panVatNo)`. Code is normalised, PAN is 9 digits, name is required.
- `code` and `panVatNo` are immutable (no methods + `updatable = false`).
- All text trimmed and within column lengths (via `Text`).
- No delete: `deactivate()` / `activate()`.
- `@Nationalized` exactly on the `NVARCHAR` columns.

### Before you change it
- [ ] **New column** = migration + field + `@Column(name=..., length=CONSTANT)`; add `@Nationalized`
      if the column is `NVARCHAR`. Startup validation catches mismatches.
- [ ] **Don't add setters.** Add an intention-revealing method that validates.
- [ ] **Don't add `@OneToMany List<Branch>`.** Query branches through the repository.
- [ ] Length constants come from OrganizationLimits` (api). Change a limit there + a migration, never a literal number here. 

### Decisions and open questions
- PAN immutable after creation; a correction procedure (admin-only, audited) is a future decision.

---

## `Branch`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/Branch.java`
**Added in:** Step 3

### What it does
JPA entity for `dbo.branch`: a physical site of a company, optionally with its own DDA licence.

### Rules it guarantees
- Always belongs to one company; never moves to another (`@JoinColumn(updatable = false)`).
- `code` normalised and immutable; unique per company (database).
- Company is loaded lazily (`FetchType.LAZY`).
- No delete: `deactivate()` / `activate()`.

### Before you change it
- [ ] Keep `@ManyToOne(fetch = LAZY)`. The JPA default (EAGER) causes N+1 queries.
- [ ] Only access `getCompany()` inside a transaction (service), never in a controller.
- [ ] "Can't add a branch to an inactive company" is checked in the **service** (File 5), not here.

---

## `Location`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/Location.java`
**Added in:** Step 3

### What it does
JPA entity for `dbo.location`: where stock sits inside a branch.

### Rules it guarantees
- Always belongs to one branch; never moves (`updatable = false`).
- `type` is immutable and stored as text (`EnumType.STRING`).
-allowSale()refuses QUARANTINE / DISPOSAL / IN_TRANSIT with a 422 SALE_NOT_ALLOWED
  (mirrors `ck_location_no_sale_from_blocked`).
- `deactivate()` also stops sales: an inactive location can never be sellable.

### Before you change it
- [ ] Never switch to `EnumType.ORDINAL`.
- [ ] **Changing a location's type** isn't supported on purpose. Create a new location and transfer stock
      (Step 7), so the stock history stays truthful.
- [ ] Any new "sale blocked" type must be added to `LocationType.canAllowSale()` **and** the CHECK constraint.

### Decisions and open questions
- Hospital departments are locations (OPD, IPD_WARD, ER, OT). Revisit if departments need their own
  attributes beyond stock (questionnaire B-5).

  ---

## `CompanyRepository`, `BranchRepository`, `LocationRepository`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/`
**Added in:** Step 3

### What they do
Spring Data repositories. Methods are implemented automatically from their names at startup.

### Rules they guarantee
- **No delete methods exist.** They extend `Repository`, not `JpaRepository`, and declare only what's used.
- **Child lookups are scoped to their parent** (`findByIdAndCompanyId`, `findByIdAndBranchId`):
  an id from another company/branch is "not found" (IDOR protection).
- Package-private: only the organization service can use them.
- Queries are parameterised; method-name typos fail at startup.
- Writes use `saveAndFlush`: SQL runs inside the service, so responses carry the real version and
  timestamps, and duplicate-key races fail inside the service.
- `existsByCompanyIdAndActiveTrue` / `existsByBranchIdAndActiveTrue` back the "no deactivating a parent
  with active children" rule.

### Before you change them
- [ ] **Never extend `JpaRepository` / `CrudRepository`.** That brings back `delete*` methods.
- [ ] **New child lookup** must include the parent id. Never expose a bare `findById` for children.
- [ ] **`exists*` checks are for friendly messages only.** The unique constraint is the real guarantee;
      a concurrent duplicate surfaces as `DataIntegrityViolationException` (→ 409, handled from File 6).
- [ ] Lists are unpaged because these tables are small. Don't copy this into large tables.

---

## `OrganizationLimits`
**Path:** `backend/src/main/java/np/pharmaplus/organization/api/OrganizationLimits.java`
**Added in:** Step 3

### What it does
The single source for field limits (code, name, PAN, licence, address, phone, email, type lengths).

### Used by
Entities (`@Column(length = ...)`), DTOs (`@Size`, File 5b), schema guard test (File 9).

### Before you change it
- [ ] A limit change = this constant + a migration altering the column, in the same commit.
      The schema guard test fails if they disagree.
- [ ] `CODE_MIN`/`CODE_MAX` must stay equal to the `Text.code()` pattern and the `ck_*_code` constraints.
- [ ] Lives in `api` so DTOs can use it. Nothing in `api` may import from `internal`.

---

## `CompanyDtos`, `BranchDtos`, `LocationDtos`
**Path:** `backend/src/main/java/np/pharmaplus/organization/api/`
**Added in:** Step 3

### What they do
Request and response records for the organization API, with Bean Validation (400 on bad input).

### Rules they guarantee
- **No mass assignment:** requests contain only client-settable fields (no id, audit fields, or version on create).
- **Immutable fields are absent from updates:** company `code`/`panVatNo`, location `type`.
- **Parent ids come from the URL**, never the body.
- **Required booleans and version are wrapper types + `@NotNull`:** a missing `active` is a 400,
  never a silent `false` (which would deactivate).
- Every update requires `version` (optimistic locking).
- All limits come from `OrganizationLimits`; codes use `Text.CODE_INPUT_REGEX`.

### Before you change them
- [ ] **Adding a field to a response** is safe. **Removing or renaming** breaks the React app: coordinate.
- [ ] **Never use primitive `boolean`/`int` for required request fields.** Use `Boolean`/`Integer` + `@NotNull`.
- [ ] **Never add `id`, `createdBy`, `companyId` or similar to request bodies.**
- [ ] **Keep names unique and descriptive** (`CreateBranchRequest`, not `Create`); OpenAPI uses simple names.
- [ ] Mapping entity → response lives in `internal` (File 6), never here.

---

## `OrganizationErrors`
**Path:** `backend/src/main/java/np/pharmaplus/organization/api/OrganizationErrors.java`
**Added in:** Step 3

| Code | HTTP | When |
| --- | --- | --- |
| `DUPLICATE_CODE` | 409 | company/branch/location code already used in its scope |
| `DUPLICATE_PAN` | 409 | another company has this PAN |
| `PARENT_INACTIVE` | 422 | creating/activating under an inactive company or branch |
| `HAS_ACTIVE_CHILDREN` | 422 | deactivating a company/branch that still has active children |
| `SALE_NOT_ALLOWED` | 422 | allow-sale on a blocked location type, or on an inactive location |

**Before you change it:** codes are an API contract. Add new ones; never rename or remove.

---

## `OrganizationMapper`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/OrganizationMapper.java`
**Added in:** Step 3

Entity → response DTO, as static methods. Called only from the service, inside a transaction.
Reads only the **id** of lazy parents (`getCompany().getId()`), which never triggers a query.

**Before you change it:** adding a response field = DTO record + one argument here. Never touch
more than the id of a lazy relationship (that would query the database, or fail outside a transaction).

---

## `OrganizationService`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/OrganizationService.java`
**Added in:** Step 3

### What it does
All business operations for companies, branches and locations. One transaction per public method.

### Write order (every write method)
1. Load, **scoped to the parent in the URL** (404 if not found or not this parent's)
2. `assertVersion(request.version())` (409 if stale)
3. Check rules (422 / 409)
4. Change the entity through its methods
5. `saveAndFlush`
6. Map to DTO

### Business rules
| Action | Rule | Error |
| --- | --- | --- |
| create company | code and PAN unique | 409 `DUPLICATE_CODE` / `DUPLICATE_PAN` |
| create branch / location | code unique within parent | 409 `DUPLICATE_CODE` |
| create/activate branch | company active | 422 `PARENT_INACTIVE` |
| create/activate location | branch active | 422 `PARENT_INACTIVE` |
| deactivate company | no active branches | 422 `HAS_ACTIVE_CHILDREN` |
| deactivate branch | no active locations | 422 `HAS_ACTIVE_CHILDREN` |
| update location | not (inactive and allows sale) | 422 `SALE_NOT_ALLOWED` |
| location allow sale | type permits sale | 422 `SALE_NOT_ALLOWED` (entity) |
| any child lookup | belongs to URL parent | 404 `NOT_FOUND` |

### Before you change it
- [ ] **Keep the write order.** Version before rules; rules before changes.
- [ ] **New update method?** It must call `assertVersion` first.
- [ ] **Normalise (construct/rename the entity) before duplicate checks.**
- [ ] **Never return entities.** Map inside the method.
- [ ] Package-private class: only this module's controller uses it. Other modules will get an `api` interface.
- [ ] Log codes and ids only, never personal data.

### Audit (Step 7, File 4b)
Every create/update writes `COMPANY_*` / `BRANCH_*` / `LOCATION_*` (`CREATED` / `UPDATED`). before/after = the response DTO's
business fields via `snapshot(...)` (Jackson `convertValue`), with `id`, `version` and the audit columns dropped. The update
`before` snapshot is taken right after `assertVersion`, before anything changes. New fields are audited automatically.

- [ ] If a DTO ever carries something sensitive, exclude it in `AUDIT_NOISE` (the secret-key guard only checks key names).

### Tests
`OrganizationIntegrationTest` (File 8) covers every row of the rules table; `companyUpdateIsAuditedWithBeforeAndAfter` (Step 7) the audit.

---

## `OrganizationController`
**Path:** `backend/src/main/java/np/pharmaplus/organization/internal/OrganizationController.java`
**Added in:** Step 3

### What it does
REST endpoints under `/api/v1/companies`. Thin: validates input (`@Valid`), calls the service,
returns DTOs with the right status code. No logic, repositories, transactions or entities.

### Endpoints
| Method | Path | Body | Success |
| --- | --- | --- | --- |
| GET | `/api/v1/companies` | | 200 |
| POST | `/api/v1/companies` | `CreateCompanyRequest` | 201 + `Location` |
| GET | `/api/v1/companies/{c}` | | 200 |
| PUT | `/api/v1/companies/{c}` | `UpdateCompanyRequest` | 200 |
| GET | `/api/v1/companies/{c}/branches` | | 200 |
| POST | `/api/v1/companies/{c}/branches` | `CreateBranchRequest` | 201 + `Location` |
| GET | `/api/v1/companies/{c}/branches/{b}` | | 200 |
| PUT | `/api/v1/companies/{c}/branches/{b}` | `UpdateBranchRequest` | 200 |
| GET | `/api/v1/companies/{c}/branches/{b}/locations` | | 200 |
| POST | `/api/v1/companies/{c}/branches/{b}/locations` | `CreateLocationRequest` | 201 + `Location` |
| GET | `/api/v1/companies/{c}/branches/{b}/locations/{l}` | | 200 |
| PUT | `/api/v1/companies/{c}/branches/{b}/locations/{l}` | `UpdateLocationRequest` | 200 |

Errors: see `OrganizationService` rules and `GlobalExceptionHandler`.

### Before you change it
- [ ] **No business logic here.** Add it to the service.
- [ ] Always write `@PathVariable("name")` explicitly.
- [ ] Creates return `201` + `Location`; updates are `PUT` with the full editable set + `version`.
- [ ] ⚠️ **No authentication yet** (gap G1). Never expose this beyond your machine before Step 4.
- [ ] **PUT replaces every editable field.** Omitted optional fields become `null` (that's how B6 in the
      live walkthrough wiped phone/email). Clients must load the current record and send all fields back.

---

## `OrganizationAccessRules`, `JdbcOrganizationHierarchy`
**Added in:** Step 4, File 11

| Endpoint | Permission | Mode |
| --- | --- | --- |
| `GET /companies` | `organization.read` | GLOBAL only (F58) |
| `POST /companies` | `organization.company.manage` | GLOBAL only |
| `GET /{c}`, `GET /{c}/branches` | `organization.read` | READ company c |
| `PUT /{c}` | `organization.company.manage` | MANAGE company c |
| `POST /{c}/branches` | `organization.branch.manage` | MANAGE company c |
| `GET /{c}/branches/{b}`, `GET …/{b}/locations` | `organization.read` | READ branch b |
| `PUT /{c}/branches/{b}` | `organization.branch.manage` | MANAGE branch b |
| `POST …/{b}/locations` | `organization.location.manage` | MANAGE branch b |
| `GET …/locations/{l}` | `organization.read` | READ location l |
| `PUT …/locations/{l}` | `organization.location.manage` | MANAGE location l |
| anything else under `/companies` | | denied |

`JdbcOrganizationHierarchy` answers "is branch/location X inside Y?" (PK lookups) for READ looking up.

### Before you change it
- [ ] New endpoint → new rule here + test; otherwise it's 403 for everyone.
- [ ] Never load a child by its ID alone: always parent-scoped (URL IDs are only claims).
- [ ] Organization IDs must stay `Long` path variables: a non-numeric ID is let through security because MVC rejects it with 400.