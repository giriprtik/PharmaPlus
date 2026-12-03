# Deployment (full stack)

## Shape
`web` (Nginx, :8088 on 127.0.0.1) → `/` React app (SPA fallback), `/api` + `/actuator/health` → `backend` → `sqlserver`.
Only `web` publishes a port. Swagger and other actuator paths return 404 at Nginx.

## Files
| File | Role |
| --- | --- |
| `backend/Dockerfile` | multi-stage; JRE runtime; non-root uid 10001; tests run in CI, not in the image build |
| `frontend/Dockerfile` | Node build → `nginx-unprivileged`; serves `dist/` |
| `frontend/nginx/default.conf` | routing, SPA fallback, caching (assets 1 y, index no-cache), blocks actuator/Swagger |
| `frontend/nginx/security-headers.conf` | CSP + nosniff + DENY + Referrer/Permissions policy, included per location |
| `deploy/docker-compose.yml` | sqlserver (no port), `db-init` (profile `init`), backend, web |
| `deploy/.env.example` | secrets template → `.env` (git-ignored) |

## First install
`cp .env.example .env` (edit) → `docker compose build` → `up -d sqlserver` → `run --rm db-init` → `up -d` →
log in with the bootstrap admin → change password → **remove `PP_BOOTSTRAP_ADMIN_*` from `.env`** → `up -d`.

## Before you change it
- [ ] Any new `location` that serves the app must `include` the security-headers snippet.
- [ ] Never publish the backend or SQL Server ports.
- [ ] Real servers: TLS in front (F52); the session cookie is `Secure`.

## Client IP behind nginx
- nginx sets `X-Forwarded-For $remote_addr` (overwrite, never append), `X-Forwarded-Proto`, `Host` on every proxied location.
- Backend trusts forwarded headers only from private-network proxies (Tomcat internal-proxies), so the audit log
  records the counter PC's IP, not nginx's. Verified by a login test that sends X-Forwarded-For.
- If the backend is ever reachable directly from outside the private network, revisit this (a client could set the header).