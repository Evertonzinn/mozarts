CREATE TABLE mozart.com_share (
 id uuid PRIMARY KEY, proposal_id uuid NOT NULL REFERENCES mozart.com_proposal(id),
 token_hash char(64) NOT NULL UNIQUE, created_at timestamptz NOT NULL DEFAULT now(),
 created_by uuid NOT NULL REFERENCES mozart.iam_account(id),
 UNIQUE(id,proposal_id)
);
CREATE INDEX com_share_proposal_idx ON mozart.com_share(proposal_id);
CREATE TABLE mozart.com_acceptance (
 proposal_id uuid PRIMARY KEY REFERENCES mozart.com_proposal(id),
 share_id uuid NOT NULL,
 signer_name varchar(120) NOT NULL CHECK(length(btrim(signer_name))>0),
 consent_version varchar(32) NOT NULL, accepted_at timestamptz NOT NULL DEFAULT now(),
 notice_status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(notice_status IN ('PENDING','SENDING','SUBMITTED','UNCERTAIN')),
 notice_updated_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY(share_id,proposal_id) REFERENCES mozart.com_share(id,proposal_id)
);
ALTER TABLE mozart.com_event ALTER COLUMN actor_id DROP NOT NULL;
ALTER TABLE mozart.com_event ADD CONSTRAINT com_event_public_actor CHECK((actor_id IS NULL)=(action='CUSTOMER_ACCEPTED'));
ALTER TABLE mozart.iam_auth_event DROP CONSTRAINT iam_auth_event_event_type_check;
ALTER TABLE mozart.iam_auth_event ADD CONSTRAINT iam_auth_event_event_type_check
 CHECK(event_type IN ('BOOTSTRAP','LOGIN_OK','LOGIN_FAILED','LOGIN_LIMITED','LOGOUT','RESET_ISSUED','RESET_COMPLETED','PROFILE_UPDATED','PROPOSAL_ACCEPTED'));
GRANT SELECT,INSERT ON mozart.com_share,mozart.com_acceptance TO mozart_runtime;
GRANT UPDATE(notice_status,notice_updated_at) ON mozart.com_acceptance TO mozart_runtime;
CREATE INDEX com_acceptance_notice_idx ON mozart.com_acceptance(notice_status,accepted_at);
