# M20 — Proposals & Contracts

Branch is a cumulative descendant of M19, including all earlier missions. V8 is additive: catalog, immutable proposal content/revisions, line items, contracts, email reservation and audit. No earlier migrations changed.

- ADMIN only, server-side authorization and CSRF. Catalog entries must be active to add to a new proposal; prices and quantities validated; monetary calculations use BigDecimal and PostgreSQL NUMERIC, BRL only. Revision preserves old rows and supersedes the prior version. Client immutable within family. Customer must exist; optional project and won lead must belong to same customer.
- Draft, issue, external acceptance/decline evidence, cancellation, supersession. Acceptance cannot occur after validity date (São Paulo). Expiration displayed from date, no scheduler. Accepted proposals are final. PDF generated in backend with PDFBox 3.0.8, paginated emerald/gold header, pricing, scope and validity. Standard font supports Portuguese; unsupported glyphs represented by Unicode codepoint labels. Draft explicitly marked. No external PDF generation services.
- SMTP send explicit administrator confirmation, existing Resend config, fixed stored customer email; PDF attached, no client-side secrets. One attempt per revision; DB reservation before SMTP; ambiguous results recorded UNCERTAIN, process crash may leave RESERVED. No automatic retry or public acceptance link; inspect Resend and reconcile before further delivery. SUBMITTED means SMTP accepted, not delivery. No live mail in tests.
- Contract generated only from accepted proposal, unique per proposal, amount inherited from backend, dates and terms, manual evidence of external signature/activation or closure/cancellation. Does not create a legally signed document, invoice, charge, installments or payment gateway; legal review and e-signature integration remain future scope. Expired active contracts display expired validity; no automatic state mutation.
- Proposals require a customer already registered/converted; link to a won CRM lead optional. Pre-conversion quote pipeline and fiscal/customer entity extensions remain future improvements.

## Local run
Fetch feature/mozart-m20-proposals-contracts. It includes M15–M19 already; do not merge each branch. Keep existing backend/.env and volume. From backend: sudo docker compose up -d --build --wait; sudo docker compose ps. V8 applies on startup; Maven downloads PDFBox at build. Root: npm run build; npx --no-install vite --host 127.0.0.1. Open /acesso/. Without backend, only public static site renders, login/CRM/operations/proposals cannot function.

## Test
Use synthetic customer and actual controlled recipient only for SMTP test; automated suite disables real email. TEST_PROJECT="mozarts-m20-test-$(date +%s)"; sudo docker compose -p "$TEST_PROJECT" --profile test run --rm test; sudo docker compose -p "$TEST_PROJECT" down. Verify PDF, financial rounding, revision, authorization, expiry, acceptance, one-contract constraint and audit.

## Release
No main merge or Bryan deployment by this mission. Main may feed existing production site deployment; publish only after all cumulative tests and deployment plan. Keep SMTP keys backend-only; backup database before migrating important data. Never delete volumes or clear Flyway history. Older code may not accept V8; use a compatible correction or validated backup in isolation. Remaining production gates include MFA, origin hardening, edge limits, migration credential separation, backup restoration and LGPD procedures.
