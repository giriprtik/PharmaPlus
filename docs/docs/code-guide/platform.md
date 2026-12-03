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