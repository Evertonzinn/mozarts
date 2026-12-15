# M15 — Backend Foundation

## Scope and baseline
Base: main f82959e2b5a53b9d682f7566f74d24ec8c047f9a. The institutional frontend and its lockfile are unchanged. The repository contained no API, migrations, Docker Compose or server deploy scripts. The Netlify config is frontend-only; ContactExperience disables submission unless explicitly built for verified Netlify Forms. M15 does not enable submission.

This document supersedes the old roadmap's mission numbering for the backend foundation only. M16 IAM, M17 dashboard and M18 CRM remain out of scope. No multi-agency tenancy, user tables, CRM tables or fake commercial data are introduced.

## Architecture
Java 21, Spring Boot 4.1.3, Spring MVC/Security/Data JPA, PostgreSQL 17, Flyway, Maven. Platform package contains API and security infrastructure; business modules will be added by mission with controller/service/repository/domain boundaries as needed. No artificial empty packages or interfaces.
The database is a separate Compose project with a dedicated volume and network, no published PostgreSQL port. Bootstrap superuser is used only for initial provisioning; migration role owns mozart schema; runtime role has USAGE only and no DDL or automatic grants. Each future migration grants minimum privileges on its own tables. Hibernate validates; Flyway owns changes. No real client data in Git.

## Local execution (not production)
Prerequisites: Git, Docker Engine + Compose v2, permission to run Docker, access to pull base images and Maven dependencies. On your local machine, in the repository:
```bash
cd backend
umask 077
test ! -e .env && (
  printf 'MOZART_BOOTSTRAP_PASSWORD=%s\n' "$(openssl rand -hex 32)"
  printf 'MOZART_MIGRATION_PASSWORD=%s\n' "$(openssl rand -hex 32)"
  printf 'MOZART_DB_PASSWORD=%s\n' "$(openssl rand -hex 32)"
) > .env
chmod 600 .env
docker compose up -d --build --wait
docker compose ps
curl --fail-with-body http://127.0.0.1:18081/api/actuator/health
curl --fail-with-body http://127.0.0.1:18081/api/v1/status
docker compose --profile test run --rm test
```
Do not regenerate passwords against an existing volume: init SQL runs only on a fresh database. If startup fails inspect `docker compose logs --tail=100 api db`; never post secrets. Port can be overridden via MOZART_LOCAL_API_PORT. Test suite expects PostgreSQL and verifies HTTP security, health, response contract and runtime privileges. Tests must pass before merge. Build/verify fetch dependencies through Maven; no host installation is required by the container workflow.

Frontend remains independently executable from repository root via npm ci, npm run build, npm run dev. Do not enable the briefing submission flag for Caddy.

## API
GET /api/v1/status — static service and API version; not readiness.
GET /api/actuator/health — aggregated availability including DB, HTTP 503 when DOWN; no internals.
All other paths and methods denied, no login mechanism. CSRF enabled and no CORS allowlist. Exception responses use Problem Details; unexpected error logs class only. No PII logs or request body logging. Health is operational, not a business endpoint.

## Future production deployment (proposal, not applied)
Inspect the actual isolated frontend deploy script, origin config and units on the host before editing. Keep frontend releases independent, select a verified free loopback port for API, route the /api prefix without stripping it in the MozArt-only Caddy configuration. Prefer no public access to actuator and direct loopback health checks; configure API exposure explicitly by endpoint. Keep database port unpublished and use a dedicated durable volume, restricted secrets outside Git, backups and restore drill. Pin reviewed image digests; define resource limits based on host measurements. Split migrations into a one-shot deployment step with migration credentials unavailable to runtime and set spring.flyway.enabled=false in runtime after migrations; current local Compose intentionally shares migration credentials with API startup. Validate config, migrate before starting new API, smoke-test private origin, then atomically switch only MozArt route. Never modify other applications or global proxy. Set appropriate production proxy forwarding only after trusted proxy topology is verified.

## Rollback
Local: docker compose down (no -v) preserves data. Do not delete volume or undo applied migrations. Production: revert only MozArt API release/routing after schema compatibility check; use forward corrective migration or restore a tested backup if necessary. Do not rollback other projects. Branch remains separate; no merge or infrastructure deployment authorized here.

## Acceptance
Manual/automated validation required: container build, full Maven tests on PostgreSQL, npm ci/build, frontend smoke test, API health and denied routes, inspect Git diff and check no secrets. M15 source implementation is not a declaration of runtime validation. Next: M16 identity after M15 passes; consider prioritizing a minimal secure lead capture earlier if business needs require it.
