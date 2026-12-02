# ADR-011: Browser login uses server sessions, not JWT

**Status:** Accepted, 2026-11-30, Step 4

## Context
The React web app is served from the same domain as the API (Nginx). Managers must be able to
lock out a dismissed or compromised user **immediately**. Counter PCs are shared.

## Decision
- Browser login uses a **server-side session** stored in SQL Server (Spring Session JDBC), identified by a
  cookie that is `HttpOnly`, `Secure`, `SameSite=Lax`, with the session ID rotated at login.
- **Idle timeout** (default 30 min) and **absolute timeout** (default 12 h).
- **CSRF protection** on state-changing requests (cookie-to-header token for the SPA).
- **No refresh tokens for the browser.** The session already provides expiry, renewal and revocation.

## Consequences
- Revoking a user = deleting their rows in `SPRING_SESSION` (instant, all devices).
- Needs CSRF handling in the React app (send the token header).
- Sessions add a small DB write per request window. Acceptable at our scale; Redis possible later.
- **Mobile (Phase 2)** will use a separate token login: short-lived access token + rotating, revocable
  refresh token stored in the database (follow-up F18). Web sessions are unaffected.

## Rejected
- **JWT access + refresh tokens for the browser:** tokens can't be revoked without rebuilding server
  state; a token in browser storage can be stolen by XSS.
- **Sessions + refresh tokens:** two overlapping mechanisms, more risk, no gain.