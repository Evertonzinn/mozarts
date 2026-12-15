# M17 — Executive Management
Base M16-C, no merge or production changes. Workspace entry remains /acesso/. Login/invite/recovery flows and institutional layout are preserved. No new package dependency. Migration V5 adds agency settings, per-account read receipts and audit event types. Existing migrations are immutable.

## Functional scope
- Responsive sidebar, collapse on desktop, drawer on mobile, account menu and logout.
- Admin dashboard uses live PostgreSQL counts of active/inactive accounts, admins, pending invites, active sessions, successful/failed logins and completed resets (rolling 24h). No commercial or financial figures before their modules exist.
- Team uses existing IAM console (ADMIN/STAFF account roles, not legal equity ownership).
- Personal notifications are derived from own eligible authentication events in last 30 days; read receipts persist. No cross-account reads or mark operations. Refresh on navigation/action; no websocket or email for notifications.
- Internal agency settings: name, contact email, phone; blank contacts initially, optimistic version check, audit. Does not modify public landing or Resend credentials.
- Audit read-only UI: paginated auth/admin events; no passwords, token hashes or IP. Names reflect current account name, not historical snapshot. Rate-limited attempts not individually audited by existing M16.
- Profile: self display name edit, email read-only, effective permissions.
- Central backend role-to-authority mapping, explicit method/path authorization and service-level actor rechecks. No arbitrary per-user ACL yet; future modules receive no grants until implemented. CRM, projects, contracts, finance etc shown as planned, not executable.

## Local validation
Keep existing backend/.env, Compose project and volume. From backend: sudo docker compose up -d --build --wait. V5 applies automatically. Root: npm run build; npx --no-install vite --host 127.0.0.1. Open /acesso/. Verify real counts, notifications read persistence, profile, settings conflict, audit and staff restriction. Run Maven integration tests in dedicated project: TEST_PROJECT="mozarts-m17-test-$(date +%s)"; sudo docker compose -p "$TEST_PROJECT" --profile test run --rm test; sudo docker compose -p "$TEST_PROJECT" down. Do not run test accounts in agency DB.

## Security/rollback
No secret added to frontend; relative same-origin APIs, CSRF remains active, session cookie HttpOnly. Public repo visibility, MFA, migration credentials isolation, audit retention, rate limiting and production proxy hardening remain gates. V5 extends audit CHECK constraints and adds tables; never delete Flyway history or volume. Downgrade to M16 code may reject V5; use a compatible corrective release or restore a verified backup in an isolated environment. No production deploy. Next: M18 commercial lead capture.
