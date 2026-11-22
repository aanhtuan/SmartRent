CREATE TABLE invoice_adjustments (
 id uuid PRIMARY KEY,invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
 item_id uuid NOT NULL REFERENCES invoice_items(id) ON DELETE RESTRICT,
 submission_key uuid NOT NULL,delta bigint NOT NULL CHECK(delta<>0 AND abs(delta)<=9999999999),
 reason varchar(1000) NOT NULL CHECK(length(btrim(reason))>0),recorded_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(invoice_id,submission_key)
);
CREATE INDEX invoice_adjustments_item_idx ON invoice_adjustments(item_id);
CREATE TABLE invoice_refunds (
 id uuid PRIMARY KEY,invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
 item_id uuid NOT NULL REFERENCES invoice_items(id) ON DELETE RESTRICT,submission_key uuid NOT NULL,
 amount bigint NOT NULL CHECK(amount>0 AND amount<=9999999999),refunded_date date NOT NULL,
 reference varchar(200) NOT NULL CHECK(length(btrim(reference))>0),recorded_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(invoice_id,submission_key),UNIQUE(invoice_id,reference)
);
CREATE INDEX invoice_refunds_item_idx ON invoice_refunds(item_id);
CREATE VIEW invoice_item_balances AS SELECT x.id,x.invoice_id,x.category,x.description,x.quantity,x.unit_rate,
 x.amount AS original_amount,
 x.amount+COALESCE((SELECT sum(a.delta) FROM invoice_adjustments a WHERE a.item_id=x.id),0) AS amount,
 COALESCE((SELECT sum(a.amount) FROM receipt_allocations a JOIN invoice_receipts r ON r.id=a.receipt_id WHERE a.item_id=x.id AND r.reversed_at IS NULL),0)
 -COALESCE((SELECT sum(f.amount) FROM invoice_refunds f WHERE f.item_id=x.id),0) AS paid
 FROM invoice_items x;
ALTER TABLE media_files DROP CONSTRAINT media_files_target_type_check;
ALTER TABLE media_files ADD CONSTRAINT media_files_target_type_check CHECK(target_type IN ('MAINTENANCE','ROOM','PROPERTY','CONTRACT','INVOICE'));
ALTER TABLE case_threads ADD CONSTRAINT case_source_required_ck CHECK(num_nonnulls(contract_id,invoice_id,maintenance_id)=1);
GRANT SELECT,INSERT ON invoice_adjustments,invoice_refunds TO "${applicationRole}";
GRANT SELECT ON invoice_item_balances TO "${applicationRole}";
