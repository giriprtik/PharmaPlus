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

## Frontend follow-ups
| # | Item | When |
| --- | --- | --- |
| F-FE1 | ESLint rule against literal strings in JSX | Before screens multiply (Step 5, File 8) |
| F-FE2 | Nepali `ne.ts` + language switch; antd locale follows i18n | When translations are ready |
| F-FE3 | Route-based code splitting (removes the 500 kB warning) | Step 5, File 9 |