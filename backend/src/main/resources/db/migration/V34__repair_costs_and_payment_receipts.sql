-- Repair quotes are part of the immutable work report. NULL preserves legacy reports.
ALTER TABLE maintenance_work_reports
  ADD COLUMN repair_amount bigint,
  ADD COLUMN payment_qr_media_id uuid REFERENCES media_files(id) ON DELETE RESTRICT,
  ADD CONSTRAINT maintenance_report_cost_ck CHECK (
    (repair_amount IS NULL AND payment_qr_media_id IS NULL) OR
    (kind = 'RESULT' AND repair_amount IS NOT NULL AND repair_amount BETWEEN 0 AND 999999999999
      AND ((repair_amount = 0 AND payment_qr_media_id IS NULL)
        OR (repair_amount > 0 AND payment_qr_media_id IS NOT NULL)))
  );
CREATE INDEX maintenance_report_qr_idx ON maintenance_work_reports(payment_qr_media_id)
  WHERE payment_qr_media_id IS NOT NULL;

-- Bind approval to a specific tenant acceptance cycle, never to a later reopening.
ALTER TABLE maintenance_report_reviews ADD COLUMN confirmation_history_id uuid
  UNIQUE REFERENCES maintenance_status_history(id) ON DELETE RESTRICT;

-- Payment owns the immutable record of a landlord's manual bank transfer.
CREATE TABLE repair_payment_receipts (
  report_id uuid PRIMARY KEY REFERENCES maintenance_work_reports(id) ON DELETE RESTRICT,
  request_id uuid NOT NULL REFERENCES maintenance_requests(id) ON DELETE RESTRICT,
  paid_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  technician_user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  amount bigint NOT NULL CHECK (amount BETWEEN 1 AND 999999999999),
  transfer_reference varchar(200) NOT NULL CHECK (length(btrim(transfer_reference)) > 0),
  note varchar(1000),
  submission_key uuid NOT NULL,
  request_digest varchar(64) NOT NULL,
  paid_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE(paid_by, submission_key)
);
CREATE INDEX repair_payment_request_idx ON repair_payment_receipts(request_id,paid_at,report_id);
CREATE INDEX repair_payment_payer_idx ON repair_payment_receipts(paid_by,paid_at,report_id);
CREATE INDEX repair_payment_technician_idx ON repair_payment_receipts(technician_user_id,paid_at,report_id);
GRANT SELECT, INSERT ON repair_payment_receipts TO "${applicationRole}";

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK(type IN (
 'MAINTENANCE_CREATED','MAINTENANCE_UPDATED','PAYMENT_REMINDER','PAYMENT_UPDATED','CONTRACT_EVENT',
 'CASE_UPDATED','UTILITY_USAGE_ALERT','TECHNICIAN_ASSIGNED','TECHNICIAN_UNASSIGNED','TECHNICIAN_REPORT',
 'TECHNICIAN_REPORT_APPROVED','TECHNICIAN_REPORT_REJECTED','REPAIR_PAYMENT_RECORDED'));
