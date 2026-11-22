CREATE TABLE contract_renewals (
 previous_id uuid PRIMARY KEY REFERENCES contracts(id) ON DELETE RESTRICT,
 successor_id uuid NOT NULL UNIQUE REFERENCES contracts(id) ON DELETE RESTRICT,
 transfer_amount bigint NOT NULL CHECK(transfer_amount>=0),
 previous_end date NOT NULL,tenant_confirmed_at timestamptz,applied_at timestamptz,
 revision bigint NOT NULL DEFAULT 0,created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK(previous_id<>successor_id)
);
CREATE TABLE contract_checkouts (
 id uuid PRIMARY KEY,contract_id uuid NOT NULL REFERENCES contracts(id) ON DELETE RESTRICT,
 revision bigint NOT NULL CHECK(revision>=0),checkout_date date NOT NULL,
 refund_amount bigint NOT NULL CHECK(refund_amount>=0),deduction_amount bigint NOT NULL CHECK(deduction_amount>=0),
 note varchar(4000) NOT NULL CHECK(length(btrim(note))>0),
 state text NOT NULL DEFAULT 'PROPOSED' CHECK(state IN ('PROPOSED','AGREED','DISPUTED','SUPERSEDED','COMPLETED')),
 tenant_response varchar(1000),tenant_confirmed_at timestamptz,completed_at timestamptz,money_reference varchar(200),
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(contract_id,revision)
);
CREATE INDEX contract_checkouts_latest_idx ON contract_checkouts(contract_id,revision DESC);
ALTER TABLE deposits DROP CONSTRAINT deposits_status_check;
ALTER TABLE deposits ADD CONSTRAINT deposits_status_check CHECK(status IN ('HELD','REFUNDED','DEDUCTED','TRANSFERRED'));
CREATE TABLE deposit_transfers (
 id uuid PRIMARY KEY,previous_contract_id uuid NOT NULL UNIQUE REFERENCES contracts(id) ON DELETE RESTRICT,
 successor_contract_id uuid NOT NULL UNIQUE REFERENCES contracts(id) ON DELETE RESTRICT,
 transferred_amount bigint NOT NULL CHECK(transferred_amount>=0),
 top_up_amount bigint NOT NULL CHECK(top_up_amount>=0),refund_amount bigint NOT NULL CHECK(refund_amount>=0),
 money_reference varchar(200) NOT NULL,recorded_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
GRANT SELECT,INSERT,UPDATE ON contract_renewals,contract_checkouts TO "${applicationRole}";
GRANT SELECT,INSERT ON deposit_transfers TO "${applicationRole}";
