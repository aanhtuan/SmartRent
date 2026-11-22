ALTER TABLE rooms ADD COLUMN max_occupants integer CHECK(max_occupants>0);
ALTER TABLE rooms DROP CONSTRAINT rooms_status_check;
ALTER TABLE rooms ADD CONSTRAINT rooms_status_check CHECK(status IN ('AVAILABLE','OCCUPIED','MAINTENANCE','INACTIVE'));
CREATE TABLE contract_residents (
 id uuid PRIMARY KEY, contract_id uuid NOT NULL REFERENCES contracts(id) ON DELETE RESTRICT,
 full_name varchar(200) NOT NULL CHECK(length(btrim(full_name))>0), phone_number varchar(30),
 move_in date NOT NULL, move_out date CHECK(move_out IS NULL OR move_out>=move_in),
 created_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX residents_contract_dates_idx ON contract_residents(contract_id,move_in,move_out);
GRANT SELECT,INSERT,UPDATE ON contract_residents TO "${applicationRole}";
