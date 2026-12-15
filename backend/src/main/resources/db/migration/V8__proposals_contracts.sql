CREATE TABLE mozart.com_service (
 id uuid PRIMARY KEY, title varchar(160) NOT NULL CHECK(length(btrim(title))>0),
 description varchar(1000) NOT NULL DEFAULT '', price numeric(12,2) NOT NULL CHECK(price>=0),
 active boolean NOT NULL DEFAULT true, version bigint NOT NULL DEFAULT 0 CHECK(version>=0)
);
CREATE TABLE mozart.com_proposal (
 id uuid PRIMARY KEY, family_id uuid NOT NULL, revision integer NOT NULL CHECK(revision>0),
 customer_id uuid NOT NULL REFERENCES mozart.crm_customer(id),
 project_id uuid REFERENCES mozart.ops_project(id), lead_id uuid REFERENCES mozart.crm_lead(id),
 customer_name varchar(160) NOT NULL, customer_email varchar(254) NOT NULL,
 title varchar(160) NOT NULL CHECK(length(btrim(title))>0), terms varchar(3000) NOT NULL,
 valid_until date NOT NULL, subtotal numeric(14,2) NOT NULL CHECK(subtotal>0),
 discount numeric(14,2) NOT NULL CHECK(discount>=0 AND discount<subtotal),
 total numeric(14,2) GENERATED ALWAYS AS (subtotal-discount) STORED,
 status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','ISSUED','ACCEPTED','REJECTED','VOID','SUPERSEDED')),
 decision_note varchar(1000) NOT NULL DEFAULT '', version bigint NOT NULL DEFAULT 0 CHECK(version>=0),
 created_by uuid NOT NULL REFERENCES mozart.iam_account(id), created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(family_id,revision), UNIQUE(id,customer_id)
);
CREATE UNIQUE INDEX com_proposal_current ON mozart.com_proposal(family_id) WHERE status NOT IN ('SUPERSEDED','VOID');
CREATE INDEX com_proposal_customer_idx ON mozart.com_proposal(customer_id,created_at DESC,id);
CREATE TABLE mozart.com_proposal_item (
 proposal_id uuid NOT NULL REFERENCES mozart.com_proposal(id), position integer NOT NULL CHECK(position BETWEEN 1 AND 30),
 service_id uuid NOT NULL REFERENCES mozart.com_service(id), title varchar(160) NOT NULL,
 quantity integer NOT NULL CHECK(quantity BETWEEN 1 AND 1000), unit_price numeric(12,2) NOT NULL CHECK(unit_price>=0),
 PRIMARY KEY(proposal_id,position)
);
CREATE TABLE mozart.com_contract (
 id uuid PRIMARY KEY, proposal_id uuid NOT NULL UNIQUE, customer_id uuid NOT NULL REFERENCES mozart.crm_customer(id),
 title varchar(160) NOT NULL, terms varchar(5000) NOT NULL CHECK(length(btrim(terms))>0),
 amount numeric(14,2) NOT NULL CHECK(amount>0), start_on date NOT NULL, end_on date NOT NULL CHECK(end_on>=start_on),
 status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','ACTIVE','ENDED','CANCELLED')),
 evidence varchar(1000) NOT NULL DEFAULT '', version bigint NOT NULL DEFAULT 0 CHECK(version>=0),
 created_at timestamptz NOT NULL DEFAULT now(), FOREIGN KEY(proposal_id,customer_id) REFERENCES mozart.com_proposal(id,customer_id)
);
CREATE TABLE mozart.com_mail (
 proposal_id uuid PRIMARY KEY REFERENCES mozart.com_proposal(id),
 status varchar(16) NOT NULL CHECK(status IN ('RESERVED','SUBMITTED','UNCERTAIN')),
 requested_at timestamptz NOT NULL DEFAULT now(), finished_at timestamptz
);
CREATE TABLE mozart.com_event (
 id uuid PRIMARY KEY, proposal_id uuid NOT NULL REFERENCES mozart.com_proposal(id),
 actor_id uuid NOT NULL REFERENCES mozart.iam_account(id), action varchar(32) NOT NULL,
 detail varchar(1000) NOT NULL DEFAULT '', occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX com_event_proposal_idx ON mozart.com_event(proposal_id,occurred_at DESC,id);
GRANT SELECT,INSERT ON mozart.com_service,mozart.com_proposal,mozart.com_proposal_item,mozart.com_contract,mozart.com_mail,mozart.com_event TO mozart_runtime;
GRANT UPDATE(title,description,price,active,version) ON mozart.com_service TO mozart_runtime;
GRANT UPDATE(status,decision_note,version) ON mozart.com_proposal TO mozart_runtime;
GRANT UPDATE(status,evidence,version) ON mozart.com_contract TO mozart_runtime;
GRANT UPDATE(status,finished_at) ON mozart.com_mail TO mozart_runtime;
