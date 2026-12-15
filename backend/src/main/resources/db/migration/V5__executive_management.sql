CREATE TABLE mozart.agency_settings (
    id uuid PRIMARY KEY CHECK (id = '00000000-0000-0000-0000-000000000001'::uuid),
    display_name varchar(120) NOT NULL CHECK (length(btrim(display_name))>0),
    contact_email varchar(254) NOT NULL DEFAULT '',
    contact_phone varchar(40) NOT NULL DEFAULT '',
    version bigint NOT NULL DEFAULT 0 CHECK (version>=0),
    updated_at timestamptz NOT NULL DEFAULT now(),
    updated_by uuid REFERENCES mozart.iam_account(id)
);
INSERT INTO mozart.agency_settings(id,display_name) VALUES ('00000000-0000-0000-0000-000000000001','MozArt');
ALTER TABLE mozart.iam_auth_event ADD CONSTRAINT iam_auth_event_account_event_unique UNIQUE(account_id,id);
CREATE TABLE mozart.iam_notification_read (
    account_id uuid NOT NULL REFERENCES mozart.iam_account(id),
    event_id uuid NOT NULL,
    read_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(account_id,event_id),
    FOREIGN KEY(account_id,event_id) REFERENCES mozart.iam_auth_event(account_id,id) ON DELETE CASCADE
);
CREATE INDEX iam_auth_event_account_time_idx ON mozart.iam_auth_event(account_id,occurred_at DESC,id DESC);
ALTER TABLE mozart.iam_auth_event DROP CONSTRAINT iam_auth_event_event_type_check;
ALTER TABLE mozart.iam_auth_event ADD CONSTRAINT iam_auth_event_event_type_check
    CHECK (event_type IN ('BOOTSTRAP','LOGIN_OK','LOGIN_FAILED','LOGIN_LIMITED','LOGOUT','RESET_ISSUED','RESET_COMPLETED','PROFILE_UPDATED'));
ALTER TABLE mozart.iam_admin_event DROP CONSTRAINT iam_admin_event_action_check;
ALTER TABLE mozart.iam_admin_event ADD CONSTRAINT iam_admin_event_action_check
    CHECK (action IN ('INVITE','ACCEPT_INVITE','CANCEL_INVITE','ENABLE','DISABLE','REVOKE_SESSIONS','SETTINGS_UPDATED'));
GRANT SELECT, UPDATE(display_name,contact_email,contact_phone,version,updated_at,updated_by) ON mozart.agency_settings TO mozart_runtime;
GRANT SELECT, INSERT ON mozart.iam_notification_read TO mozart_runtime;
GRANT SELECT ON mozart.iam_auth_event, mozart.iam_admin_event TO mozart_runtime;
GRANT UPDATE(display_name) ON mozart.iam_account TO mozart_runtime;
