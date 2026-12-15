CREATE TABLE mozart.fin_category (
 id uuid PRIMARY KEY, direction varchar(3) NOT NULL CHECK(direction IN ('IN','OUT')),
 title varchar(100) NOT NULL CHECK(length(btrim(title))>0), UNIQUE(direction,title), UNIQUE(id,direction)
);
INSERT INTO mozart.fin_category(id,direction,title) VALUES
 ('00000000-0000-0000-0000-000000002101','IN','Contratos de serviços'),
 ('00000000-0000-0000-0000-000000002102','IN','Outras receitas'),
 ('00000000-0000-0000-0000-000000002103','OUT','Software e assinaturas'),
 ('00000000-0000-0000-0000-000000002104','OUT','Publicidade e mídia'),
 ('00000000-0000-0000-0000-000000002105','OUT','Fornecedores e terceiros'),
 ('00000000-0000-0000-0000-000000002106','OUT','Despesas administrativas');
CREATE TABLE mozart.fin_schedule (
 contract_id uuid PRIMARY KEY REFERENCES mozart.com_contract(id),
 installments integer NOT NULL CHECK(installments BETWEEN 1 AND 60),
 first_due date NOT NULL, amount numeric(14,2) NOT NULL CHECK(amount>0),
 created_by uuid NOT NULL REFERENCES mozart.iam_account(id), created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE mozart.fin_entry (
 id uuid PRIMARY KEY, request_id uuid NOT NULL, created_by uuid NOT NULL REFERENCES mozart.iam_account(id),
 direction varchar(3) NOT NULL CHECK(direction IN ('IN','OUT')),
 category_id uuid NOT NULL, title varchar(180) NOT NULL CHECK(length(btrim(title))>0),
 amount numeric(14,2) NOT NULL CHECK(amount>0), due_on date NOT NULL,
 customer_id uuid REFERENCES mozart.crm_customer(id), project_id uuid REFERENCES mozart.ops_project(id),
 contract_id uuid REFERENCES mozart.fin_schedule(contract_id), installment integer,
 state varchar(12) NOT NULL DEFAULT 'OPEN' CHECK(state IN ('OPEN','SETTLED','CANCELLED')),
 version bigint NOT NULL DEFAULT 0 CHECK(version>=0), created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(created_by,request_id), UNIQUE(contract_id,installment),
 FOREIGN KEY(category_id,direction) REFERENCES mozart.fin_category(id,direction),
 CHECK((contract_id IS NULL AND installment IS NULL) OR (contract_id IS NOT NULL AND installment BETWEEN 1 AND 60 AND direction='IN'))
);
CREATE INDEX fin_entry_state_due ON mozart.fin_entry(state,due_on,id);
CREATE INDEX fin_entry_project ON mozart.fin_entry(project_id);
CREATE TABLE mozart.fin_movement (
 id uuid PRIMARY KEY, entry_id uuid NOT NULL REFERENCES mozart.fin_entry(id), actor_id uuid NOT NULL REFERENCES mozart.iam_account(id),
 kind varchar(10) NOT NULL CHECK(kind IN ('SETTLE','REVERSE')),
 amount numeric(14,2) NOT NULL CHECK(amount>0), occurred_on date NOT NULL,
 method varchar(16) NOT NULL CHECK(method IN ('PIX','TRANSFER','CARD','CASH','BOLETO','OTHER')),
 reference varchar(180) NOT NULL, reverses_id uuid UNIQUE REFERENCES mozart.fin_movement(id),
 created_at timestamptz NOT NULL DEFAULT now(),
 CHECK((kind='REVERSE')=(reverses_id IS NOT NULL))
);
CREATE INDEX fin_movement_entry ON mozart.fin_movement(entry_id,created_at DESC,id);
CREATE INDEX fin_movement_date ON mozart.fin_movement(occurred_on);
CREATE TABLE mozart.fin_event (
 id uuid PRIMARY KEY, entry_id uuid NOT NULL REFERENCES mozart.fin_entry(id), actor_id uuid NOT NULL REFERENCES mozart.iam_account(id),
 action varchar(16) NOT NULL CHECK(action IN ('CREATED','SETTLED','REVERSED','CANCELLED')),
 detail varchar(500) NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX fin_event_entry ON mozart.fin_event(entry_id,created_at DESC,id);
GRANT SELECT,INSERT ON mozart.fin_category,mozart.fin_schedule,mozart.fin_entry,mozart.fin_movement,mozart.fin_event TO mozart_runtime;
GRANT UPDATE(state,version) ON mozart.fin_entry TO mozart_runtime;
