CREATE TABLE mozart.iam_account (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND length(email) > 0),
    display_name varchar(120) NOT NULL CHECK (length(btrim(display_name)) > 0),
    password_hash varchar(100) NOT NULL,
    role varchar(16) NOT NULL CHECK (role IN ('ADMIN','STAFF')),
    active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE mozart.iam_session (
    token_hash char(64) PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES mozart.iam_account(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at)
);
CREATE INDEX iam_session_account_idx ON mozart.iam_session(account_id);
CREATE INDEX iam_session_expiry_idx ON mozart.iam_session(expires_at);
CREATE TABLE mozart.iam_login_limit (
    scope varchar(80) NOT NULL,
    bucket bigint NOT NULL,
    attempts integer NOT NULL CHECK (attempts > 0),
    PRIMARY KEY (scope, bucket)
);
CREATE INDEX iam_login_limit_bucket_idx ON mozart.iam_login_limit(bucket);
CREATE TABLE mozart.iam_auth_event (
    id uuid PRIMARY KEY,
    account_id uuid REFERENCES mozart.iam_account(id),
    event_type varchar(24) NOT NULL CHECK (event_type IN ('BOOTSTRAP','LOGIN_OK','LOGIN_FAILED','LOGIN_LIMITED','LOGOUT')),
    occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX iam_auth_event_time_idx ON mozart.iam_auth_event(occurred_at);
GRANT SELECT, INSERT ON mozart.iam_account TO mozart_runtime;
GRANT SELECT, INSERT, DELETE ON mozart.iam_session TO mozart_runtime;
GRANT SELECT, INSERT, UPDATE, DELETE ON mozart.iam_login_limit TO mozart_runtime;
GRANT INSERT ON mozart.iam_auth_event TO mozart_runtime;
