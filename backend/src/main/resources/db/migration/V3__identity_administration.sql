CREATE TABLE mozart.iam_invitation (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND length(email)>0),
    display_name varchar(120) NOT NULL CHECK (length(btrim(display_name))>0),
    role varchar(16) NOT NULL CHECK (role IN ('ADMIN','STAFF')),
    token_hash char(64) NOT NULL UNIQUE,
    issued_by uuid NOT NULL REFERENCES mozart.iam_account(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL CHECK (expires_at>created_at)
);
CREATE INDEX iam_invitation_expiry_idx ON mozart.iam_invitation(expires_at);
CREATE TABLE mozart.iam_admin_event (
    id uuid PRIMARY KEY,
    actor_id uuid NOT NULL REFERENCES mozart.iam_account(id),
    subject_id uuid NOT NULL,
    action varchar(32) NOT NULL CHECK (action IN ('INVITE','ACCEPT_INVITE','CANCEL_INVITE','ENABLE','DISABLE','REVOKE_SESSIONS')),
    occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX iam_admin_event_time_idx ON mozart.iam_admin_event(occurred_at);
GRANT SELECT, INSERT, UPDATE, DELETE ON mozart.iam_invitation TO mozart_runtime;
GRANT UPDATE(active) ON mozart.iam_account TO mozart_runtime;
GRANT INSERT ON mozart.iam_admin_event TO mozart_runtime;
