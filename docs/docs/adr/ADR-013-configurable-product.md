# ADR-013: Rules in code, values in settings

**Status:** Accepted, 2026-12-01. **Amended by [ADR-018](ADR-018-platform-services.md)** (2026-12-03): settings are global for now (per company → F64), defaults live in code (not seeded), key names and ranges differ, see ADR-018.

## Context
Discovery answers repeatedly say "depends on client" or "make it changeable". Each customer needs
different thresholds without a code change or redeployment.

## Decision
- **Rules live in code; numbers and switches live in settings.** Code reads values through one
  `SettingsService`, never from constants.
- **Settings module** (Step 5): typed settings, validated ranges, per company with an installation-wide
  fallback, changed in the **admin panel**, every change audited. Defaults seeded by migration.
- **Operations values** (database URL, secrets, ports) stay in environment / `application.yml`. Not in the admin panel.
- **Custom fields** (customer-specific extras): `custom_field_definition` + `custom_field_value` tables,
  for display, search and notes **only**, never in pricing, stock, tax or compliance (F24).

## Initial settings and defaults
| Key | Default | Range | Source |
| --- | --- | --- | --- |
| `session.idle-minutes` | 10 | 1–240 | Discovery A8/A9 |
| `session.max-hours` | 24 | 0 = unlimited, 1–168 | Discovery A9 |
| `login.max-failed-attempts` | 5 | 3–20 | Discovery A10 |
| `login.lock-minutes` | 15 | 1–1440 | Discovery A10 |
| `inventory.near-expiry-months` | 1 | 0–24 | Discovery B3 |
| `credit.period-days` | 45 | 0–365 | Discovery C2 |
| `hospital.ward-substore-enabled` | true | | Discovery B7 |
| `hospital.issue-to-patient-enabled` | true | | Discovery B7 |
| `modules.distribution / retail / hospital` | per licence | | Product editions |

## Consequences
- Until Step 5, Step 4's session/login values come from `application.yml` (`pharmaplus.security.*`)
  and move into settings then (F20).
- Every new threshold is added as a setting with a default, a range and a test.