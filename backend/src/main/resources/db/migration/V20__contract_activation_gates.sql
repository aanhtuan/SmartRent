ALTER TABLE contracts DROP CONSTRAINT contracts_status_check;
ALTER TABLE contracts ADD CONSTRAINT contracts_status_check CHECK(status IN ('DRAFT','PENDING_CONFIRMATION','CONFIRMED','ACTIVE','EXPIRED','TERMINATED','CANCELLED'));
ALTER TABLE contracts ADD COLUMN landlord_handover_at timestamptz,
 ADD COLUMN tenant_handover_at timestamptz,ADD COLUMN activation_at timestamptz,
 ADD COLUMN legacy_activation boolean NOT NULL DEFAULT false;
-- Historical records remain effective without inventing signatures, deposit or handover evidence.
UPDATE contracts SET legacy_activation=true WHERE status IN ('ACTIVE','EXPIRED','TERMINATED');
