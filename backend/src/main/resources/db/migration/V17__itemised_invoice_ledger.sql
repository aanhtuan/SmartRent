-- Separate new ledger from legacy total-only payments; never invent historical received dates.
CREATE TABLE invoices (
 id uuid PRIMARY KEY, contract_id uuid NOT NULL REFERENCES contracts(id) ON DELETE RESTRICT,
 billing_period date NOT NULL CHECK(extract(day FROM billing_period)=1), due_date date NOT NULL,
 issue_state text NOT NULL DEFAULT 'DRAFT' CHECK(issue_state IN ('DRAFT','ISSUED','VOID')),
 revision bigint NOT NULL DEFAULT 0 CHECK(revision>=0), issued_at timestamptz,
 adjustment_reason varchar(1000), created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(contract_id,billing_period), CHECK(due_date>=billing_period),
 CHECK((issue_state='DRAFT' AND issued_at IS NULL) OR issue_state<>'DRAFT')
);
CREATE INDEX invoices_contract_idx ON invoices(contract_id);
CREATE TABLE invoice_items (
 id uuid PRIMARY KEY, invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
 category text NOT NULL CHECK(category IN ('RENT','ELECTRICITY','WATER','INTERNET','PARKING','GARBAGE','OTHER','ADJUSTMENT')),
 description varchar(300) NOT NULL CHECK(btrim(description)<>''),
 amount bigint NOT NULL CHECK(amount>0 AND amount<=9999999999),
 quantity numeric(12,2), unit_rate numeric(12,2), CHECK(quantity IS NULL OR quantity>=0), CHECK(unit_rate IS NULL OR unit_rate>=0)
);
CREATE INDEX invoice_items_invoice_idx ON invoice_items(invoice_id);
CREATE TABLE invoice_receipts (
 id uuid PRIMARY KEY, invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
 submission_key uuid NOT NULL, request_digest varchar(64) NOT NULL,
 amount bigint NOT NULL CHECK(amount>0 AND amount<=9999999999), received_date date NOT NULL,
 method text NOT NULL CHECK(method IN ('CASH','BANK_TRANSFER')), reference varchar(200) NOT NULL,
 confirmed_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 confirmed_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 reversed_at timestamptz, reversal_reason varchar(1000),
 UNIQUE(invoice_id,submission_key), UNIQUE(invoice_id,method,reference),
 CHECK((reversed_at IS NULL AND reversal_reason IS NULL) OR (reversed_at IS NOT NULL AND btrim(reversal_reason)<>''))
);
CREATE INDEX invoice_receipts_invoice_idx ON invoice_receipts(invoice_id);
CREATE INDEX invoice_receipts_received_idx ON invoice_receipts(received_date) WHERE reversed_at IS NULL;
CREATE TABLE receipt_allocations (
 receipt_id uuid NOT NULL REFERENCES invoice_receipts(id) ON DELETE RESTRICT,
 item_id uuid NOT NULL REFERENCES invoice_items(id) ON DELETE RESTRICT,
 amount bigint NOT NULL CHECK(amount>0), PRIMARY KEY(receipt_id,item_id)
);
CREATE INDEX receipt_allocations_item_idx ON receipt_allocations(item_id);
CREATE TABLE invoice_proofs (
 id uuid PRIMARY KEY, invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
 submitted_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 submission_key uuid NOT NULL, note varchar(1000) NOT NULL CHECK(btrim(note)<>''),
 state text NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','REVIEWED','REJECTED')),
 response varchar(1000), created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(invoice_id,submission_key)
);
CREATE INDEX invoice_proofs_invoice_idx ON invoice_proofs(invoice_id);
GRANT SELECT,INSERT,UPDATE ON invoices,invoice_items,invoice_receipts,receipt_allocations,invoice_proofs TO "${applicationRole}";
