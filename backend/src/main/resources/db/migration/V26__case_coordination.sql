CREATE TABLE case_threads (
 id uuid PRIMARY KEY,
 source_type text NOT NULL CHECK(source_type IN ('contract','invoice','maintenance_request')),
 contract_id uuid REFERENCES contracts(id) ON DELETE RESTRICT,
 invoice_id uuid REFERENCES invoices(id) ON DELETE RESTRICT,
 maintenance_id uuid REFERENCES maintenance_requests(id) ON DELETE RESTRICT,
 landlord_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,tenant_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 source_id uuid NOT NULL, revision bigint NOT NULL DEFAULT 0 CHECK(revision>=0),
 UNIQUE(source_type,source_id),
 CHECK((source_type='contract' AND source_id=contract_id AND invoice_id IS NULL AND maintenance_id IS NULL)
 OR (source_type='invoice' AND source_id=invoice_id AND contract_id IS NULL AND maintenance_id IS NULL)
 OR (source_type='maintenance_request' AND source_id=maintenance_id AND contract_id IS NULL AND invoice_id IS NULL))
);
CREATE TABLE case_messages (
 id uuid PRIMARY KEY,thread_id uuid NOT NULL REFERENCES case_threads(id) ON DELETE RESTRICT,
 author_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,submission_key uuid NOT NULL,
 body varchar(4000) NOT NULL CHECK(length(btrim(body))>0),created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(thread_id,author_id,submission_key)
);
CREATE INDEX case_messages_thread_idx ON case_messages(thread_id,created_at,id);
CREATE TABLE case_appointments (
 id uuid PRIMARY KEY,thread_id uuid NOT NULL REFERENCES case_threads(id) ON DELETE RESTRICT,
 author_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,submission_key uuid NOT NULL,
 starts_at timestamptz NOT NULL,ends_at timestamptz NOT NULL CHECK(ends_at>starts_at),
 note varchar(1000) NOT NULL CHECK(length(btrim(note))>0),
 state text NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','ACCEPTED','DECLINED','REPLACED')),
 responded_by uuid REFERENCES users(id) ON DELETE RESTRICT,responded_at timestamptz,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(thread_id,author_id,submission_key)
);
CREATE INDEX case_appointments_thread_idx ON case_appointments(thread_id,created_at,id);
CREATE UNIQUE INDEX case_one_pending_appointment_idx ON case_appointments(thread_id) WHERE state='PENDING';
ALTER TABLE maintenance_requests DROP CONSTRAINT maintenance_requests_status_check;
ALTER TABLE maintenance_requests ADD CONSTRAINT maintenance_requests_status_check CHECK(status IN ('PENDING','PROCESSING','AWAITING_CONFIRMATION','COMPLETED','CANCELLED'));
ALTER TABLE maintenance_status_history DROP CONSTRAINT maintenance_status_history_status_check;
ALTER TABLE maintenance_status_history ADD CONSTRAINT maintenance_status_history_status_check CHECK(status IN ('PENDING','PROCESSING','AWAITING_CONFIRMATION','COMPLETED','CANCELLED'));
ALTER TABLE maintenance_requests ADD COLUMN completion_note varchar(1000),ADD COLUMN workflow_revision bigint NOT NULL DEFAULT 0;
ALTER TABLE maintenance_status_history ADD COLUMN action_note varchar(1000);
GRANT SELECT,INSERT,UPDATE ON case_threads,case_appointments TO "${applicationRole}";
GRANT SELECT,INSERT ON case_messages TO "${applicationRole}";
ALTER TABLE maintenance_status_history ALTER COLUMN reason TYPE varchar(1000);
CREATE INDEX case_threads_landlord_idx ON case_threads(landlord_id);
CREATE INDEX case_threads_tenant_idx ON case_threads(tenant_id);
CREATE TABLE case_reads(thread_id uuid NOT NULL REFERENCES case_threads(id) ON DELETE RESTRICT,reader_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,revision bigint NOT NULL,PRIMARY KEY(thread_id,reader_id));
GRANT SELECT,INSERT,UPDATE ON case_reads TO "${applicationRole}";
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK(type IN ('MAINTENANCE_CREATED','MAINTENANCE_UPDATED','PAYMENT_REMINDER','PAYMENT_UPDATED','CONTRACT_EVENT','CASE_UPDATED'));
