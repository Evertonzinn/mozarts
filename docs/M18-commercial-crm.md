# M18 — CRM & captação comercial
Base M17. Migration V6 adds crm_lead, crm_event and a minimal crm_customer registry for handoff to M19. Existing IAM, SMTP and migrations are preserved. No extra dependency or third-party browser SDK.

## Scope
- Six pipeline stages; paginated Kanban columns with change of stage through an explicit form (no drag/drop yet).
- Manual lead creation; institutional briefings with CSRF, validation, explicit consent version/time, honeypot, email/global rate limits (3/50 per five minutes), and unique request UUID. Repeated equal request returns acceptance without duplicate row; mismatched payload returns conflict. Rate limit still applies to retries.
- Backend toggles public submission, default off. The form checks status and submits only same-origin, no Netlify Forms. Response 202 means the lead is persisted, not that an email was delivered.
- ADMIN sees all, assigns active accounts and converts QUALIFIED/PROPOSAL leads. STAFF sees and updates only owned leads, including notes and follow-up; cannot reassign or convert. New web leads are unassigned. Manual leads are assigned to creator. WON is terminal, LOST may be reopened. Mutations use account/lead locks and version checks; conversion reuses existing client by normalized email without overwriting existing client data.
- Follow-up time is stored with timezone and displayed locally; overdue indicator; history per lead. Notes and changes audited in CRM history, not duplicated into IAM audit.
- Metrics computed by backend: total, open, won, lost, overdue and conversion of closed opportunities = WON/(WON+LOST), null when denominator zero.
- Optional generic email notice after commit for each new public briefing, using existing Resend SMTP credentials. No prospect details in email, no retry guarantee; bounded in-memory worker. SMTP failure does not undo the lead. No automatic follow-up messaging.
- No actual proposal, invoice, contract or project generated. M19 will build customer/project management. Full-text search, drag/drop, editable contact data, legal retention/deletion workflow and individual permissions remain future work.

## Local
Preserve backend/.env and existing database. Fetch branch feature/mozart-m18-commercial-crm. From backend, run sudo docker compose up -d --build --wait. V6 applied on startup.
CRM manual entry works without public submission. To test form, add MOZART_CRM_PUBLIC_ENABLED=true to backend/.env; optionally add MOZART_CRM_NOTIFY_TO=your_verified_internal_email (one trusted recipient, not the SMTP key). Existing MOZART_MAIL_ENABLED and SMTP configuration must remain intact. Restart API via Compose. Root: npm run build; npx --no-install vite --host 127.0.0.1. Test institutional form at /#contato, inspect CRM at /acesso/. Do not expose local Vite to internet. Use synthetic data for testing.
Run isolated integration suite: TEST_PROJECT="mozarts-m18-test-$(date +%s)"; sudo docker compose -p "$TEST_PROJECT" --profile test run --rm test; sudo docker compose -p "$TEST_PROJECT" down. Tests enable public capture by test property only, disable SMTP.

## Production gate
Public capture stays disabled until HTTPS, edge rate limits and request-body limits, privacy notice and retention policy, backup/restore, migration secret separation, MFA/admin policy and origin hardening are validated. Existing fixed-window DB limits are abuse mitigation, not DDoS protection. Use separate production SMTP credential. Never include secrets in Vite environment or frontend. Conversion deduplication by email is an initial business rule; legal customer/entity model will evolve in M19.
Rollback: do not delete volumes or reverse V6 manually. Older application may reject new migration history; deploy compatible corrective release or restore verified backup in isolation. No deployment or merge to main performed.
