CREATE TABLE mozart.iam_password_reset (
    account_id uuid PRIMARY KEY REFERENCES mozart.iam_account(id),
    token_hash char(64) NOT NULL UNIQUE,
    issued_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at > issued_at)
);
CREATE INDEX iam_password_reset_expiry_idx ON mozart.iam_password_reset(expires_at);
GRANT SELECT, INSERT, UPDATE, DELETE ON mozart.iam_password_reset TO mozart_runtime;
GRANT UPDATE(password_hash) ON mozart.iam_account TO mozart_runtime;
ALTER TABLE mozart.iam_auth_event DROP CONSTRAINT iam_auth_event_event_type_check;
ALTER TABLE mozart.iam_auth_event ADD CONSTRAINT iam_auth_event_event_type_check
    CHECK (event_type IN ('BOOTSTRAP','LOGIN_OK','LOGIN_FAILED','LOGIN_LIMITED','LOGOUT','RESET_ISSUED','RESET_COMPLETED'));
