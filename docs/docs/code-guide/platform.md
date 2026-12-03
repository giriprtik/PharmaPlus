# Platform module (`np.pharmaplus.platform`)
## Settings (Step 7)
- "(shared.settings)": every setting with type, default, min/max (security floors), client visibility.
- Only admin-changed values are stored in `app_setting`; no row = default. Reset = delete the row.
- "(shared.settings)": read interface for other modules (`value`, `intValue`).
- Never rename a key after release (renaming = silent reset to default).
- Per-company overrides: follow-up F64.

- API: `GET /api/v1/settings` (manage), `PUT /{key}` `{value, version}`, `POST /{key}/reset` `{version}`,
  `GET /client` (any signed-in user; client-visible keys only). Permission `platform.settings.manage`, GLOBAL, SYSTEM_ADMIN (V009).
- Version: null while at default; a mismatch → 409. Errors: `UNKNOWN_SETTING` 404, `INVALID_SETTING_VALUE` 422 (setting, reason, min, max).
- Reads: 30 s snapshot, cleared after commit; other servers converge within 30 s.
- Module rule: settings API in `shared.settings` so identity can read it without depending on platform.

## Audit log (Step 7, File 4)
- Table `audit_log` (V001), append-only: the database denies UPDATE/DELETE to `pp_runtime` (proven by DatabaseSetupIntegrationTest).
- API in `shared.audit` (any module may use it): `AuditLog.record(event)` joins the caller's transaction (rolled back
  with the change); `recordIndependently(event)` commits on its own (failed logins, rejected overrides).
- `AuditEvent.of(action).entity(type, id).before(map).after(map).reason(text)`: only the fields that matter, never whole
  objects. Keys that look like secrets (password, hash, token, session, cookie, secret, otp) are refused.
- Filled in automatically: actor (signed-in user, else "system"; login passes it explicitly), client IP, correlation ID
  (one per HTTP request, shared by all its rows).
- `AuditAction` names are stored: never rename one after release.
- Writer: `platform.internal.JdbcAuditLog` (plain INSERTs, no entity).
- Read: `GET /api/v1/audit` (from, to, action, actorId, entityType, entityId, page, size ≤ 200). Default last 30 days,
  newest first, `hasMore` paging (no total count). Permission `platform.audit.read`, GLOBAL, SYSTEM_ADMIN + OWNER (V010).
- Times are UTC in the table and bound/read as UTC (never via the JVM's zone).
- Company-scoped audit viewing needs `company_id` on rows: F69.