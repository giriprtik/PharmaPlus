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
- Backend setting in `application.yml`: `request.header.forwarded.strategy: web-server` (as set in Step 7, 4a; the web server's
  remote-IP handling with its default internal-proxies list).
  If you rename or move it, `AuditTrailIntegrationTest.loginRecordsSuccessWithTheForwardedClientIp` fails: an unknown
  property name is silently ignored by Spring Boot, so that test is the proof that it works.

## Environment variables removed in Step 7
`PP_LOGIN_MAX_FAILED_ATTEMPTS`, `PP_LOGIN_LOCKOUT_DURATION`, `PP_PASSWORD_MIN_LENGTH` no longer exist: lockout and the password
minimum are admin settings now (Settings screen). Remove them from any `.env`. `PP_SESSION_IDLE_TIMEOUT` remains only as the
pre-login fallback; signed-in sessions use the admin setting.

## What to watch in the logs
| Log line | Meaning | Action |
| --- | --- | --- |
| `BS calendar loaded: 2070 to 2090` (INFO, startup) | calendar data valid | none |
| `BS calendar review needed: ...` (WARN, startup + daily 06:00 NPT) | a year isn't confirmed against the official calendar | an admin checks the printed calendar and confirms the year (expected until Q-CAL-1 is done) |
| `BS calendar needs attention NOW: ...` (ERROR) | next year's data is missing and New Year is close | add next year's data **before 1 Baisakh**, or dating stops |
| startup fails with `BS ... starts ... but BS ... ends the day before ...` | calendar data doesn't add up | fix the year by migration |

## Upgrade notes
- Step 7 adds migrations V008–V011 (settings, permissions, audit indexes, BS calendar). They run automatically at startup.
- After upgrading, sign in as an admin: the calendar banner appears until the years are confirmed.