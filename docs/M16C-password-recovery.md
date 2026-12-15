# M16-C — Password recovery by SMTP
Resend via Spring Mail, TLS required, sender and API key exclusive to MozArt. No change to Motora, production or other repositories. V4 adds hash-only reset tokens, 15 min expiration, one active token per account, single use, password update + session revocation in one transaction. Reset is allowed only for active accounts; inactivation deletes pending codes. Login and reset use the same account row lock. Codes are sent in email body, never URL, API response, logs or plaintext database. No automatic login after reset.

Forgot returns the same HTTP 202 for eligible, unknown, inactive and rate-limited accounts when enabled. 2 requests per email hash and 30 globally per fixed 5 min bucket; bounded in-memory SMTP worker (one thread, queue 32) separates response timing from account lookup and delivery. Queue is intentionally not durable; failed/overloaded delivery requires user to request again. A rejected/failed SMTP operation is not reported as delivered; logs contain no address/code or provider exception details. SMTP health is excluded from global database/application health; monitor delivery separately. Production still needs edge rate limits, audit retention and monitoring.

## Enable locally
1. Add mozarts.com.br in Resend Domains. Copy only provider-supplied SPF/DKIM records into the MozArt Cloudflare zone; do not replace unrelated DNS records.
2. Create a sending-only API key restricted to the verified MozArt domain. Never reuse Motora credentials.
3. Edit existing backend/.env (do not regenerate DB secrets):
```
MOZART_MAIL_ENABLED=true
MOZART_MAIL_FROM=no-reply@mozarts.com.br
MOZART_MAIL_API_KEY=<your private sending key>
```
4. chmod 600 .env; sudo docker compose up -d --build --wait. Access localhost /acesso/, log out, choose Esqueci minha senha. Check inbox, enter code and new password, then login. Previous sessions must fail.
5. Default is disabled; endpoint returns 503 uniformly until enabled. Test project never receives SMTP credentials from Compose. Verify with isolated automated tests before real delivery.

No automatic invitation emails, authenticated password change, MFA or custom ACL in this increment. No production merge/deploy. V4 is additive except extending existing audit CHECK; older Flyway artifact may reject newer history. Keep database intact and use forward correction or verified pre-upgrade backup.
