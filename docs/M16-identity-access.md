# M16-A — Identity & Access Foundation

Extends the M15 branch, not main. No production deployment, no changes to the institutional frontend. This increment implements initial administrator bootstrap, login, current identity, logout, fixed 8h opaque sessions with SHA-256 token hashes, BCrypt cost 12, role gating, CSRF and PostgreSQL-backed attempt limits. No public registration. No client organization or multi-tenancy yet. No recovery, account management UI, MFA or complete permission model; these are later increments. No real credentials in Git.

## Local upgrade
From the existing M15 checkout, fetch and switch to feature/mozart-m16-identity-access. Keep the existing backend/.env and Compose project name; do not regenerate DB passwords or delete volumes. Run docker compose up -d --build --wait from backend. Flyway applies V2, an additive migration. Check logs and health.

## Bootstrap
Run from backend with a real interactive terminal:
```bash
sudo docker compose run --rm --no-deps api --spring.main.web-application-type=none --mozart.bootstrap.enabled=true
```
Prompts for email/name/password without echo. No password in arguments or environment. One-time creation serialized with a PostgreSQL advisory transaction lock; refuses if any accounts exist. No reset/backdoor. Use only on a fresh agency database. The app runtime can insert accounts for the bootstrap workflow; future administrative endpoints must enforce authorization.

## HTTP contract
Same origin only. First GET /api/v1/auth/csrf, store response token in memory and use the returned headerName on POSTs. Include cookies (same-origin). POST /api/v1/auth/login JSON email/password -> 200 account (id,email,displayName,role), 401 invalid, 429 limit. Fetch CSRF again after login/logout. GET /api/v1/auth/me -> current account, 403 if anonymous. GET /api/v1/auth/admin/check -> 204 ADMIN, 403 others. POST /api/v1/auth/logout -> 204 and revoke current session. M15 health/status remain public; all other routes denied. Cookies HttpOnly, SameSite Strict, Secure by default (local profile explicitly disables Secure for HTTP loopback). No JWT or token in JSON. Never expose local profile on a public origin.

Rate limits: fixed five-minute buckets, 8 attempts per normalized email hash and 100 globally; database shared across instances. This is an initial safeguard, not production-grade edge protection; global limit can be abused for denial of service. No client IP trust or proxy assumptions. Auth events store event type, account ID if known and time, never password or raw token. Rate-limited attempts are represented by counters, not individual audit rows. Retention/pruning of audit events and operational access are pending.

## Testing
Run integration tests using a dedicated temporary Compose project, NOT the agency's existing database (the tests create synthetic accounts). From backend:
```bash
TEST_PROJECT="mozarts-m16-test-$(date +%s)"
sudo docker compose -p "$TEST_PROJECT" --profile test run --rm test
sudo docker compose -p "$TEST_PROJECT" down
```
Down without -v preserves the test volume. Test database is isolated; never bootstrap real accounts there. Tests exercise CSRF, invalid credentials, role boundaries and replay after logout. M15 tests also run. Build and test results are pending local execution.

## Operational risks and production gate
No production readiness claim. M15 migration credentials are still available at startup; split them before deployment. Configure HTTPS, trusted proxy, edge limits, audit retention, reset/invitation, account lifecycle, permission checks, backup/restore and testing. Repository is public; no production operational secrets. The next increment adds account lifecycle, granular permissions, recovery/invitation and UI. Public briefing stays disabled until M18.

## Rollback
Switch to M15 code and rebuild only the MozArt API if needed; V2 is additive and must not be deleted/reversed by hand. Validate Flyway compatibility before downgrade: older artifact does not contain V2 and may fail validation; use a corrective release or restore a verified pre-upgrade backup in an isolated environment. Do not remove volumes or touch other projects.
