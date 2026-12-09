# Frontend (React)

**Path:** `frontend/` · Vite + React + TypeScript · Node ≥ 22

## Run locally
1. Backend on 8080 (`SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run` in `backend/`).
2. `cd frontend && npm install` (first time) then `npm run dev`.
3. Open **http://localhost:5173** (never :8080 in the browser).

## Dev proxy (`vite.config.ts`)
`/api` and `/actuator` are proxied to `http://127.0.0.1:8080`, so the browser sees one origin: the session cookie
(SameSite=Strict) and CSRF work as in production, with no CORS. Use `127.0.0.1` (IPv4): the backend doesn't listen on IPv6.

### Before you change it
- [ ] Never call the backend by absolute URL (`http://localhost:8080/...`) from frontend code: always relative `/api/...`.
- [ ] Never add CORS to the backend to "fix" a dev problem; fix the proxy instead.
- [ ] Commit `package-lock.json`; builds use `npm ci`.

---

## UI library, theme, i18n (Step 5, File 2)
- **Ant Design** (`antd`): components, tables, forms, date pickers. Chosen for its free full-featured Table and Form.
- `src/theme.ts`: brand tokens (`colorPrimary`, radius, font with Devanagari fallback). **Only place for colours.**
- `src/app/AppProviders.tsx`: `ConfigProvider` (theme + antd locale) + `AntApp` (message/notification/modal hooks).
- `src/i18n/`: `en.ts` (all English text), `index.ts` (i18next setup), `i18next.d.ts` (type-checked keys).

### Rules
- Every user-visible string comes from `t('...')`. No literal text in JSX.
- Variables go through interpolation (`{{name}}`), never string concatenation.
- New text: add the key to `en.ts` (later also `ne.ts`, same keys).

## API client (Step 5, File 5): `src/api/`
| File | Role |
| --- | --- |
| `schema.d.ts` | **Generated** from `/v3/api-docs` (`npm run api:types`, backend running locally). Never edit; commit it |
| `client.ts` | `api` (typed openapi-fetch client) + `call()` (data or `ApiError`) + `onUnauthenticated()` |
| `csrf.ts` | reads `XSRF-TOKEN` cookie; fetches one from `/api/v1/auth/csrf` when missing |
| `errors.ts` | `Problem`, `ApiError` (`status`, `code`), `toProblem()` |

Usage: `await call(() => api.GET('/api/v1/companies/{companyId}', { params: { path: { companyId } } }))`.
Behaviour: writes get `X-XSRF-TOKEN`; `CSRF_TOKEN_INVALID` → refresh + retry once; `UNAUTHENTICATED` → listeners;
network failure → `NETWORK_ERROR`.

### Before you change it
- [ ] API change in the backend → `npm run api:types` in the same PR.
- [ ] Screens never call `fetch` directly; they use `call(() => api...)`.
- [ ] Screens branch on `error.code`, and show translated text, not `detail`.

## Auth state (Step 5, File 6): `src/auth/`, `src/app/queryClient.ts`
| Piece | Role |
| --- | --- |
| `useMe()` | current user or `null` (logged out is not an error) |
| `useLogin()` / `useLogout()` / `useChangePassword()` | mutations; login and logout **clear all cached data** (shared PCs) |
| `useSessionEndedListener()` via `AuthEvents` | any `UNAUTHENTICATED` → clear cache, user = `null` |
| `can(user, Permission.X)` | show/hide UI only; the backend enforces |
| `createQueryClient()` | retries only network/5xx, never 4xx; writes never retried |

### Before you change it
- [ ] Never `refetchInterval` with the session (keeps it alive forever, F53).
- [ ] New backend permission → add it to `Permission` in the same PR.
- [ ] `endSession` keeps the `me` query (removing a loading `me` restarts it → loop); the listener only ends a session that was active.
- [ ] Never `queryClient.clear()` or remove the `me` query: screens subscribe to it. Use `removeAllExceptMe()` + `setQueryData(ME_KEY, …)`.

## Login page (Step 5, File 7): `src/auth/LoginPage.tsx`, `src/api/errorMessage.ts`
- Ant Design form; required + max lengths mirror `IdentityLimits` (50 / 128).
- Errors by `code` via `errorMessageKey()` → translated text. Every login failure shows the same message + a policy hint.
- On failure: password cleared, username kept. Double-submit guarded.
- `App.tsx` is temporary: loading → login → "signed in" → sign out. Replaced by routing in File 9.

### Before you change it
- [ ] Never display `error.detail` or distinguish failure causes on the login page.
- [ ] Keep `autoComplete="username"` / `"current-password"`.

## Change password (Step 5, File 8): `src/auth/ChangePasswordPage.tsx`, `src/auth/passwordPolicy.ts`
- Shown **instead of the app** while `me.mustChangePassword` (forced); voluntary use from the user menu in File 9.
- Confirm mismatch checked in the browser; `CURRENT_PASSWORD_INCORRECT` → error on that field;
  `PASSWORD_POLICY_VIOLATION` → translated checklist using the server's `minLength` / `maxBytes`.
- On success: `useChangePassword` stores the refreshed user → app opens; toast "Password changed."

### Before you change it
- [ ] New backend password rule → add it to `PASSWORD_RULES` + `password.rules.*` in the same PR.
- [ ] Never hard-code the minimum length.

## Organization screens (Step 5, File 10a): `src/organization/`
| File | Role |
| --- | --- |
| `orgApi.ts` | TanStack Query hooks; keys mirror the URL hierarchy (`['companies', c, 'branches', b, 'locations']`) |
| `types.ts` | aliases of generated schema types; `LOCATION_TYPES`, `NO_SALE_TYPES` (mirrors backend) |
| `CompaniesPage`, `CompanyDetailPage`, `BranchDetailPage` | list → company (+ branches) → branch (+ locations) |
| `CompanyFormModal`, `BranchFormModal`, `LocationFormModal` | create/edit; code/PAN/type fixed after creation; `active` only when editing |
| `useOrgRules.ts` | browser checks mirroring backend rules |
| `components/PageTitle`, `components/StatusTag` | shared page heading and Active/Inactive tag |

**Conflicts (409 `CONCURRENT_MODIFICATION`):** the mutation reloads the record; the form's `key` includes the version, so it
refills with the latest values and shows the translated message. **Errors** map by code in `api/errorMessage.ts`.

### Before you change it
- [ ] Forms send `version` from the record the user saw, never a freshly fetched one.
- [ ] New backend error code → add it to `errorMessage.ts` + `en.ts`.
- [ ] Changing `LocationType.canAllowSale()` → update `NO_SALE_TYPES`.

## Frontend tests
Vitest + jsdom (`npm test`, also in CI). `src/api/client.test.ts`: GET data; CSRF header on writes; token fetched when
missing; problem → `ApiError`; CSRF retry once; `UNAUTHENTICATED` notifies (wrong password doesn't); network error.
`useAuth.test.tsx`: me null/user, login clears cache, logout clears even on failure, session end clears; `permissions.test.ts`: `can()`.
Test helpers in `src/test/`: `setup.ts` (i18n + matchMedia for Ant Design), `http.ts` (fetch stubs, CSRF cookie), `render.tsx` (`renderWithProviders`). `LoginPage.test.tsx`: required fields, failed login, success; `errorMessage.test.ts`.
`setup.ts` also runs Testing Library's `cleanup()` after each test (we don't use Vitest globals).
`ChangePasswordPage.test.tsx`: mismatch, wrong current, policy checklist, success; `passwordPolicy.test.ts`
Query inside dialogs with within(await screen.findByRole('dialog')): table headers can share labels with form fields
`CompaniesPage.test.tsx`: list, button visibility, limited access, duplicate-code error; `routeFetch()` helper answers stubbed calls by "METHOD /path".
## Users screens (Step 6, File 7): `src/users/`
`UsersPage` (search, status tags), `UserDetailPage` (profile, actions with confirmations, roles table), `UserModals`
(create with generated temporary password + first role, add role, edit profile, reset password), `ScopeFields`
(level → company → branch → location; companies = all for GLOBAL admins, own COMPANY scopes otherwise),
`UserLabels` (role/scope labels, status tags), `usersApi` (hooks; every change refreshes list + detail).
Self-protection mirrored in the UI (no deactivate/reset/revoke on yourself); the backend enforces ADR-017.
Tests: `tempPassword.test.ts` (length, no look-alike characters, unique), `UsersPage.test.tsx` (status tags, "New user" only with manage).
Backend additions for these screens: `GrantView.scopeName` ("Company / Branch / Location") and `UserSummary.version` (profile edits send it back; stale → 409).
After any backend DTO change: restart the backend, then `npm run api:types` (it reads the spec from the running backend on 8080).

## Frontend follow-ups
| # | Item | When |
| --- | --- | --- |
| F-FE1 | ESLint rule against literal strings in JSX | Before screens multiply (Step 5, File 8) |
| F-FE2 | Nepali `ne.ts` + language switch; antd locale follows i18n | When translations are ready |
| F-FE3 | Route-based code splitting (removes the 500 kB warning) | Step 5, File 9 |
| F-FE4 | CI check that `schema.d.ts` matches the backend's spec | Before a second developer joins |
| F-FE6 | Idle warning uses the server's per-session timeout (backend sets it at sign-in from the setting since Step 7, File 3) | Step 7, File 7 |
| F-FE7 | Vitest `pool: 'vmThreads'` (or `isolate: false`): jsdom is created once per test file | When the suite gets slow |


## Platform pieces (Step 7, File 7a): `src/platform/`
`types.ts` (calendar types from the schema), `bsDate.ts` (`formatBs` "2083-08-17", `formatBsLong` "Mangsir 17, 2083",
`formatAd`), `platformApi.ts` (`useCalendarToday`, `useCalendarReadiness` (GLOBAL settings admins only), `useClientSettings`),
`ReadinessBanner` (above every page's content: CRITICAL red, REVIEW_NEEDED yellow, nothing when OK), `TodayBadge` (header).
- [ ] No `refetchInterval` on session-authenticated queries: polling keeps the session alive forever (F53). Use `staleTime`.
- [ ] Month names come from i18n (`platform.months.m1…m12`); the Nepali translation adds बैशाख… later (F-FE2).
Tests: `bsDate.test.ts`, `ReadinessBanner.test.tsx` (warning, critical, no request without the permission).

## Settings screen (Step 7, 7c): `src/platform/SettingsPage.tsx`, `settingsApi.ts`, `settingLabels.ts`
Table of every setting (label + help from i18n, value with unit, default, range, last change); edit in a modal with an
`InputNumber` limited to the range (2 decimals for DECIMAL settings); reset only for changed ones. Sends the `version` it
saw (null at default) → 409 on a concurrent change. Every change refreshes the settings list, the client values and the
calendar banner. Menu item only for GLOBAL `platform.settings.manage` (nav items support `global: true`).
- [ ] A new backend setting needs a row in `settingLabels.ts` + `settings.items.<id>` texts (otherwise the raw key shows).
Tests: `SettingsPage.test.tsx` (labels/units/range/last change; edit sends value + version).


"openapi-fetch calls fetch(Request): inspect writes via mock.calls[i][0] (a Request), .method, .url, await req.clone().json()."

## Audit log viewer (Step 7, 7d): `src/platform/AuditPage.tsx`, `AuditChanges.tsx`, `auditApi.ts`
Filters (dates → [start of first day, start of the day after last) as instants; action; record type + id), newest first,
"Load more" via `useInfiniteQuery` + the API's `hasMore` (no total count). Expanding a row shows before/after per field
(changes highlighted), reason and request ID. Users link to `/users/:id`. Menu only for GLOBAL `platform.audit.read`.
- [ ] A new backend `AuditAction` needs `AUDIT_ACTIONS` + `audit.actions.<NAME>` (the `satisfies` check fails if the API drops one).
- [ ] A new audited entity type needs `AUDIT_ENTITIES` + `audit.entities.<Type>`.
Tests: `AuditPage.test.tsx` (labels + user link, expanded before/after, load more only with `hasMore`).

## Calendar screen (Step 7, 7e): `src/platform/CalendarPage.tsx`, `calendarApi.ts`, `StatusTag.tsx`
Today card (BS, AD, fiscal year and its bounds, data status); years table (1 Baisakh, 12 month lengths, total, status,
who confirmed); Confirm dialog lists what to compare with the printed calendar and needs a tick ("I checked … they match");
sends `version` (409 if changed meanwhile); a mismatch means "don't confirm, contact support" (editing is F71). Converter AD↔BS.
Confirming refreshes years, the banner and today. The banner links to `/calendar`. Menu: GLOBAL `platform.settings.manage`.
Tests: `CalendarPage.test.tsx` (statuses, Confirm only where needed, tick required, version sent).

## Number series screen (Step 7, 7f): `src/platform/NumberingPage.tsx`, `numbering.ts`, `numberingApi.ts`
Company picker (auto when only one; kept in `?company=`), series table (type, whole company / branch name, pattern, digits,
this year's next number or "Full", issued this year, In use), New series (type → default pattern, company-wide or one branch),
Edit only while unused. `numbering.ts` mirrors the server's `NumberPattern` (same checks, order and reason names, live preview);
the server stays the authority. Menu: `platform.numbering.manage` at any scope (company owners see their own companies).
`organization/useCompaniesFor(permission)`: companies a user may act on for a permission (GLOBAL → all; else own COMPANY grants);
used by user admin (`ScopeFields`) and numbering.
- [ ] A rule change in `NumberPattern` must change `numbering.ts` and `numbering.test.ts` in the same commit.
Tests: `numbering.test.ts` (the server's cases), `NumberingPage.test.tsx` (auto company, lock when in use, live check + preview).

## Loading (Step 7, 7g)
Screens are `React.lazy` (App.tsx) and render inside `<Suspense>` in `AppLayout`, so the shell stays while a screen loads.
Login, change-password, home and not-found load eagerly (needed at once). A new screen is added as a lazy import.
`AuditPage` reads `actorId`, `entityType`, `entityId` from the address: link to `/audit?actorId=5` from any screen.

"Startup bundle ~970 kB (~315 kB gzipped): React, router, antd core, i18n, query. chunkSizeWarningLimit: 1000 in vite.config.ts; if it's exceeded, do F-FE8 before raising it."

## Catalogue setup (Step 8, 7a): `src/catalog/`
`/catalog` (menu: `catalog.read`, **any scope**). Tabs (lazy, `destroyOnHidden`): Units (full list), Manufacturers and
Generics (server search `q` + paging, `keepPreviousData`). Manage actions only with `catalog.manage`: Add/Edit
(`EntryModal`; code create-only), Activate/Deactivate (`RowActions`; deactivate asks first).
`catalogApi.ts`: one query key root `['catalog']`; every catalogue mutation invalidates it. Toggles are typed per
resource (openapi-fetch needs literal paths). Code rules live on the server; the UI shows help text + the 422.
Tests: `CatalogSetupPage.test.tsx` (reader sees no actions, manager adds a unit, server-side search).

- Categories tab: flat API list → tree (`categoryTree.ts`: `buildTree`, `parentOptions`); add top-level / sub-category
  (not below level 3), edit = rename + move (parent picker greys out self, descendants and parents with no room).
  Server rules stay authoritative (`CATEGORY_TREE_INVALID` reasons).
- Custom fields tab: code and type fixed after create; options only for SELECT (tags, add/reorder only); a warning when
  turning on Required (affects every product's next edit).
Tests: `categoryTree.test.ts`, 2 more in `CatalogSetupPage.test.tsx`.

## Products (Step 8, 7c): `src/catalog/ProductsPage.tsx`, `ProductEditPage.tsx`, `SearchSelects.tsx`, `productOptions.ts`
- List `/products`: server search + kind / category (incl. sub-categories) / status filters; barcode box =
  `GET /catalog/barcodes/{code}` (product + exact pack + saleable) — the POS will use the same call.
- Editor `/products/new` (catalog.manage), `/products/:id` (catalog.read; disabled inputs without manage). One Save sends
  the whole aggregate (C19). Fields not valid for the kind are cleared before sending. Base unit, existing pack sizes and
  base flag are disabled after creation (C18); existing packs can't be removed, only deactivated.
- Manufacturer/generic pickers search the server (debounced) and only offer active entries; the current value stays
  visible even if inactive (C16).
- 422 `PRODUCT_RULES_VIOLATED` → list of rule texts (`products.violations.*`); custom-field reasons go under each field.
- Enum lists in `productOptions.ts` are type-checked against the generated schema: a new backend value breaks the build.
Tests: `ProductsPage.test.tsx`, `ProductEditPage.test.tsx`, routing in `App.test.tsx`.