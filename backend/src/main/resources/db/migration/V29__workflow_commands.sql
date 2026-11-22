-- Command receipts make retries durable across process restarts. Module-owned stores
-- serialize on the resource before looking up a receipt.
CREATE TABLE contract_operation_commands (
 contract_id uuid NOT NULL REFERENCES contracts(id) ON DELETE RESTRICT,
 actor_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 submission_key uuid NOT NULL, action varchar(40) NOT NULL, request_digest varchar(64) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(contract_id,actor_id,submission_key)
);
CREATE TABLE maintenance_commands (
 request_id uuid NOT NULL REFERENCES maintenance_requests(id) ON DELETE RESTRICT,
 actor_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 submission_key uuid NOT NULL,request_digest varchar(64) NOT NULL,
 created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(request_id,actor_id,submission_key)
);
GRANT SELECT,INSERT ON contract_operation_commands,maintenance_commands TO "${applicationRole}";
