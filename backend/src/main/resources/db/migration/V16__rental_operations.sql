-- Preserve existing contracts: unknown historical prices remain NULL.
ALTER TABLE rooms ADD COLUMN monthly_rent bigint CHECK(monthly_rent >= 0),
  ADD COLUMN area_m2 numeric(8,2) CHECK(area_m2 > 0),
  ADD COLUMN description varchar(4000), ADD COLUMN source_url varchar(600),
  ADD COLUMN image_urls jsonb NOT NULL DEFAULT '[]'::jsonb CHECK(jsonb_typeof(image_urls)='array');
ALTER TABLE contracts ADD COLUMN monthly_rent bigint CHECK(monthly_rent >= 0),
  ADD COLUMN deposit_amount bigint CHECK(deposit_amount >= 0);
CREATE TABLE tenant_intake_codes (
  user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE RESTRICT,
  code_hash varchar(64) NOT NULL UNIQUE,
  expires_at timestamptz NOT NULL,
  consumed_at timestamptz
);
GRANT SELECT,INSERT,UPDATE ON tenant_intake_codes TO "${applicationRole}";
