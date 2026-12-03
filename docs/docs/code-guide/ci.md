# CI, dependencies and the merge flow

## CI (`.github/workflows/ci.yml`), on every PR and push to main
| Job | Runs |
| --- | --- |
| `backend` | `./mvnw -B verify` (all tests, Testcontainers SQL Server); reports uploaded on failure |
| `frontend` | `npm ci`, `npm run lint`, `npm test`, `npm run build`, `npm audit --omit=dev --audit-level=high` |
| `images` | `docker build` of backend and frontend (catches broken Dockerfiles; not a required check) |

## Dependabot (`.github/dependabot.yml`)
Weekly (Monday, Nepal time): Maven (Spring grouped), npm (React grouped, dev tooling grouped); monthly: GitHub Actions.

## Branch protection (`protect-main` ruleset)
PR required (0 approvals while solo), checks `backend` + `frontend` required and up to date, no force push, no deletion,
no bypass. Squash merge only; head branches auto-deleted.

## Daily flow
`git switch -c step5/<file>` → commit → `git push -u origin HEAD` → PR → green → **Squash and merge** → `git switch main && git pull`.

## Before you change it
- [ ] Renaming a CI job changes the required check name: update the ruleset at the same time.
- [ ] Never add secrets to the workflow; use GitHub encrypted secrets.
- [ ] Keep `node-version` and `java-version` in step with the project (`engines`, `pom.xml`).

## Held-back updates
| Dependency | Held at | Why | Release when |
| --- | --- | --- | --- |
| `typescript` | 6.x (majors ignored in `dependabot.yml`) | typescript-eslint peer range `<6.1.0` | typescript-eslint supports 7.x |
| `openapi-typescript` | 7.13.0, run via `npx` (not a project dependency) | peer `typescript ^5`, project is on 6 | a release supports TypeScript 6: then make it a devDependency again |

Rule: never merge with `--force` / `--legacy-peer-deps`; hold the update and record it here.