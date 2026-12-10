ALTER TABLE users ADD COLUMN session_revision bigint NOT NULL DEFAULT 0
  CHECK (session_revision >= 0);

CREATE TABLE tenant_account_events (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  actor_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  action varchar(30) NOT NULL CHECK (action IN ('LOCKED', 'UNLOCKED', 'PASSWORD_RESET')),
  revision bigint NOT NULL CHECK (revision > 0),
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE(user_id, revision)
);
CREATE INDEX tenant_account_events_user_created_idx
  ON tenant_account_events(user_id, created_at DESC, id DESC);
CREATE INDEX tenant_account_events_actor_idx ON tenant_account_events(actor_id);
GRANT SELECT, INSERT ON tenant_account_events TO "${applicationRole}";
