CREATE TABLE mozart.crm_customer (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email=lower(btrim(email))),
    display_name varchar(120) NOT NULL,
    company varchar(120) NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE mozart.crm_lead (
    id uuid PRIMARY KEY,
    request_id uuid UNIQUE,
    source varchar(12) NOT NULL CHECK (source IN ('WEB','MANUAL')),
    display_name varchar(120) NOT NULL CHECK (length(btrim(display_name))>0),
    email varchar(254) NOT NULL CHECK (email=lower(btrim(email))),
    company varchar(120) NOT NULL DEFAULT '',
    service varchar(80) NOT NULL CHECK (length(btrim(service))>0),
    briefing varchar(3000) NOT NULL CHECK (length(btrim(briefing))>0),
    consent_at timestamptz,
    consent_version varchar(32),
    stage varchar(16) NOT NULL DEFAULT 'NEW' CHECK (stage IN ('NEW','CONTACTED','QUALIFIED','PROPOSAL','WON','LOST')),
    owner_id uuid REFERENCES mozart.iam_account(id),
    follow_up_at timestamptz,
    customer_id uuid REFERENCES mozart.crm_customer(id),
    version bigint NOT NULL DEFAULT 0 CHECK (version>=0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((source='WEB' AND request_id IS NOT NULL AND consent_at IS NOT NULL AND consent_version IS NOT NULL) OR
           (source='MANUAL' AND request_id IS NULL AND consent_at IS NULL AND consent_version IS NULL)),
    CHECK ((stage='WON' AND customer_id IS NOT NULL) OR (stage<>'WON' AND customer_id IS NULL))
);
CREATE INDEX crm_lead_stage_idx ON mozart.crm_lead(stage,created_at DESC,id DESC);
CREATE INDEX crm_lead_owner_idx ON mozart.crm_lead(owner_id,created_at DESC,id DESC);
CREATE INDEX crm_lead_follow_up_idx ON mozart.crm_lead(follow_up_at) WHERE stage NOT IN ('WON','LOST');
CREATE TABLE mozart.crm_event (
    id uuid PRIMARY KEY,
    lead_id uuid NOT NULL REFERENCES mozart.crm_lead(id),
    actor_id uuid REFERENCES mozart.iam_account(id),
    action varchar(24) NOT NULL CHECK (action IN ('CREATED','UPDATED','NOTE','CONVERTED')),
    detail varchar(2000) NOT NULL DEFAULT '',
    occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX crm_event_lead_idx ON mozart.crm_event(lead_id,occurred_at DESC,id DESC);
GRANT SELECT, INSERT ON mozart.crm_customer TO mozart_runtime;
GRANT SELECT, INSERT ON mozart.crm_lead TO mozart_runtime;
GRANT UPDATE(stage,owner_id,follow_up_at,customer_id,version,updated_at) ON mozart.crm_lead TO mozart_runtime;
GRANT SELECT, INSERT ON mozart.crm_event TO mozart_runtime;
