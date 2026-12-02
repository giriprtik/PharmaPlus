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