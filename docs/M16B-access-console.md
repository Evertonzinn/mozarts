# M16-B — Access Console
Extends M16-A without merging main. Separate Vite HTML entry /acesso/; institutional files, analytics, and briefing unchanged. Dev/preview proxy only /api to loopback 18081. Never expose local Vite or local-profile API to the public network. No fake metrics, no business dashboard. Production Caddy routing is not changed; review separately.

V3 adds invitations and immutable-by-runtime administrative audit events. Invitations expire after 24h, carry 256-bit opaque random codes stored only as SHA-256 hashes; reissue invalidates previous code, accept consumes in transaction, password chosen by recipient. An administrator manually delivers the one-time code over a verified private channel. No SMTP integration or publicly accessible registration. Expired invitation cleanup, audit retention, and edge request limiting for public invitation acceptance are pending.

Admin permissions iam:read and iam:manage are currently role-derived; no custom per-user ACL. Staff cannot access list or mutation APIs. Administrative changes serialize with a DB advisory lock and recheck actor role/active state; self-inactivation blocked, other accounts can be disabled/enabled, sessions revoked, outstanding invitations from disabled issuer cancelled. Login locks the account row before session creation to coordinate with disable/revoke. Existing M16-A sessions continue to work. No role-edit, password recovery, MFA or audit query UI in this increment.

Local:
- fetch and switch to feature/mozart-m16b-access-console; preserve backend/.env and volume.
- backend: sudo docker compose up -d --build --wait (Flyway V3).
- bootstrap only if no administrator exists: sudo docker compose run --rm --no-deps api --spring.main.web-application-type=none --mozart.bootstrap.enabled=true
- root: npm ci && npm run build; npx --no-install vite --host 127.0.0.1
- open http://127.0.0.1:5173/acesso/ (or port printed by Vite).
- create invite, accept as separate browser/private window, login as STAFF, verify refusal of admin APIs, revoke staff session from administrator, verify new login works after revocation but not after inactivation.
- tests: from backend, create TEST_PROJECT="mozarts-m16b-test-$(date +%s)" and run sudo docker compose -p "$TEST_PROJECT" --profile test run --rm test; then sudo docker compose -p "$TEST_PROJECT" down. Never run synthetic test accounts in operational database.

Rollback: V3 additive; never delete Flyway history or volume. Older artifact may reject unknown migration. Use a corrective release carrying V3 or restore a verified pre-upgrade backup to isolated database. No production deployment performed. Next: account password change/recovery, policy hardening, audit query and production gates.
