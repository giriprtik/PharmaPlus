# ADR-012: One installation per customer, cloud-first, on-prem capable

**Status:** Accepted, 2026-12-01

## Context
PharmaPlus is a **product** sold to independent pharmacies, distributors and hospitals.
Hosting differs per customer (unknown today); servers run Windows and Linux; hospitals may require
on-premises data; the default database is SQL Server Express (free, 10 GB per database).

## Decision
- **One installation per customer:** each customer gets its own application instance and its **own
  database**. No shared database, no `tenant_id` columns.
- **Cloud-first:** by default we host each customer's installation. **The same build** installs
  on-premises for customers who need it (hospitals, unreliable internet).
- Inside one installation, a customer can run several companies, branches and warehouses.
- **SQL Server Express** per customer by default; Standard / Azure SQL when a customer outgrows it
  (no code change).

## Consequences
- **IRD Electronic Billing Procedure §7(ख) applies to cloud hosting:** server inside Nepal (IRD informed),
  operator registered in Nepal, IRD access, an Annex 7 three-way agreement (producer, server operator, customer),
  and **each taxpayer's data stored separately**, which our one-database-per-customer design satisfies.
- Manual billing during an outage needs the tax office's **prior approval** (EBP §8ख), so offline POS (F26)
  matters more for cloud customers.
- Customer data is physically separate: no cross-customer leak through a missed filter.
- Upgrades run per installation: deployment and migrations must be scripted for the whole fleet (F32).
- **Cloud customers depend on internet:** a documented downtime procedure (F31); offline POS in Phase 2 (F26).
- Express limits (10 GB per database, ~1.4 GB RAM): database-size monitoring and audit archiving (F22).
- Per-customer behaviour comes from settings, not code forks (ADR-013).

## Rejected
- **Shared multi-tenant SaaS** (`tenant_id` on every row): one missing filter leaks another pharmacy's
  data; would require retrofitting every table built so far; still needs a separate on-prem build for hospitals.