CREATE TABLE property_change_history (
  id uuid PRIMARY KEY,
  property_id uuid NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
  changed_by_user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  changed_by_email varchar(320) NOT NULL,
  name_before varchar(200),
  name_after varchar(200),
  address_before text,
  address_after text,
  status_before text,
  status_after text,
  changed_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CHECK ((name_before IS NULL) = (name_after IS NULL)),
  CHECK ((address_before IS NULL) = (address_after IS NULL)),
  CHECK ((status_before IS NULL) = (status_after IS NULL)),
  CHECK (name_before IS NULL OR name_before IS DISTINCT FROM name_after),
  CHECK (address_before IS NULL OR address_before IS DISTINCT FROM address_after),
  CHECK (status_before IS NULL OR status_before IS DISTINCT FROM status_after),
  CHECK (
    name_before IS NOT NULL
    OR address_before IS NOT NULL
    OR status_before IS NOT NULL
  )
);

CREATE INDEX property_change_history_property_changed_idx
  ON property_change_history (property_id, changed_at DESC, id DESC);
CREATE INDEX property_change_history_changed_by_idx
  ON property_change_history (changed_by_user_id);

GRANT SELECT, INSERT ON property_change_history TO "${applicationRole}";
