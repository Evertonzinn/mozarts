ALTER TABLE mozart.crm_customer ADD COLUMN kind varchar(12) NOT NULL DEFAULT 'UNDEFINED' CHECK(kind IN ('UNDEFINED','PF','PJ')),
    ADD COLUMN legal_name varchar(160) NOT NULL DEFAULT '',
    ADD COLUMN document varchar(14),
    ADD COLUMN phone varchar(40) NOT NULL DEFAULT '',
    ADD COLUMN address varchar(240) NOT NULL DEFAULT '',
    ADD COLUMN city varchar(100) NOT NULL DEFAULT '',
    ADD COLUMN state varchar(2) NOT NULL DEFAULT '' CHECK(state='' OR state ~ '^[A-Z]{2}$'),
    ADD COLUMN postal_code varchar(8) NOT NULL DEFAULT '' CHECK(postal_code='' OR postal_code ~ '^[0-9]{8}$'),
    ADD COLUMN version bigint NOT NULL DEFAULT 0 CHECK(version>=0),
    ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now(),
    ADD CONSTRAINT crm_customer_document_format CHECK(document IS NULL OR
        (kind='PF' AND document ~ '^[0-9]{11}$') OR (kind='PJ' AND document ~ '^[A-Z0-9]{12}[0-9]{2}$'));
CREATE UNIQUE INDEX crm_customer_document_unique ON mozart.crm_customer(document) WHERE document IS NOT NULL;

CREATE TABLE mozart.ops_project (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES mozart.crm_customer(id),
    title varchar(160) NOT NULL CHECK(length(btrim(title))>0),
    description varchar(3000) NOT NULL DEFAULT '',
    owner_id uuid NOT NULL REFERENCES mozart.iam_account(id),
    status varchar(16) NOT NULL DEFAULT 'PLANNED' CHECK(status IN ('PLANNED','ACTIVE','PAUSED','DONE','CANCELLED')),
    priority varchar(10) NOT NULL CHECK(priority IN ('LOW','NORMAL','HIGH','URGENT')),
    start_on date NOT NULL,
    due_on date NOT NULL CHECK(due_on>=start_on),
    version bigint NOT NULL DEFAULT 0 CHECK(version>=0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ops_project_customer_idx ON mozart.ops_project(customer_id);
CREATE INDEX ops_project_owner_idx ON mozart.ops_project(owner_id);
CREATE INDEX ops_project_status_due_idx ON mozart.ops_project(status,due_on);
CREATE TABLE mozart.ops_task (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES mozart.ops_project(id),
    title varchar(160) NOT NULL CHECK(length(btrim(title))>0),
    description varchar(3000) NOT NULL DEFAULT '',
    assignee_id uuid NOT NULL REFERENCES mozart.iam_account(id),
    priority varchar(10) NOT NULL CHECK(priority IN ('LOW','NORMAL','HIGH','URGENT')),
    status varchar(16) NOT NULL DEFAULT 'TODO' CHECK(status IN ('TODO','DOING','REVIEW','DONE')),
    due_on date NOT NULL,
    version bigint NOT NULL DEFAULT 0 CHECK(version>=0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ops_task_project_idx ON mozart.ops_task(project_id,status,due_on,id);
CREATE INDEX ops_task_assignee_idx ON mozart.ops_task(assignee_id,project_id);
CREATE TABLE mozart.ops_deliverable (
    id uuid PRIMARY KEY,
    task_id uuid NOT NULL REFERENCES mozart.ops_task(id),
    title varchar(160) NOT NULL CHECK(length(btrim(title))>0),
    artifact_url varchar(1000) NOT NULL CHECK(artifact_url LIKE 'https://%'),
    submitted_by uuid NOT NULL REFERENCES mozart.iam_account(id),
    status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    reviewer_id uuid REFERENCES mozart.iam_account(id),
    review_note varchar(1000) NOT NULL DEFAULT '',
    reviewed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK((status='PENDING' AND reviewer_id IS NULL AND reviewed_at IS NULL) OR
          (status<>'PENDING' AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CHECK(status<>'REJECTED' OR length(btrim(review_note))>0)
);
CREATE INDEX ops_deliverable_task_idx ON mozart.ops_deliverable(task_id,created_at DESC,id);
CREATE UNIQUE INDEX ops_deliverable_one_pending ON mozart.ops_deliverable(task_id) WHERE status='PENDING';
CREATE TABLE mozart.ops_event (
    id uuid PRIMARY KEY,
    customer_id uuid REFERENCES mozart.crm_customer(id),
    project_id uuid REFERENCES mozart.ops_project(id),
    actor_id uuid NOT NULL REFERENCES mozart.iam_account(id),
    action varchar(32) NOT NULL CHECK(action IN ('CUSTOMER_CREATED','CUSTOMER_UPDATED','PROJECT_CREATED','PROJECT_UPDATED','TASK_CREATED','TASK_UPDATED','TASK_STATUS','DELIVERABLE_SUBMITTED','DELIVERABLE_REVIEWED')),
    subject_id uuid NOT NULL,
    detail varchar(1000) NOT NULL DEFAULT '',
    occurred_at timestamptz NOT NULL DEFAULT now(),
    CHECK((customer_id IS NULL) <> (project_id IS NULL))
);
CREATE INDEX ops_event_project_idx ON mozart.ops_event(project_id,occurred_at DESC,id);
CREATE INDEX ops_event_customer_idx ON mozart.ops_event(customer_id,occurred_at DESC,id);
GRANT UPDATE(kind,legal_name,document,phone,address,city,state,postal_code,display_name,company,version,updated_at) ON mozart.crm_customer TO mozart_runtime;
GRANT SELECT,INSERT ON mozart.ops_project,mozart.ops_task,mozart.ops_deliverable,mozart.ops_event TO mozart_runtime;
GRANT UPDATE(title,description,owner_id,status,priority,start_on,due_on,version,updated_at) ON mozart.ops_project TO mozart_runtime;
GRANT UPDATE(title,description,assignee_id,priority,status,due_on,version,updated_at) ON mozart.ops_task TO mozart_runtime;
GRANT UPDATE(status,reviewer_id,review_note,reviewed_at) ON mozart.ops_deliverable TO mozart_runtime;
