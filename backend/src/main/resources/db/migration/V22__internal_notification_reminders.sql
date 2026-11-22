-- One reminder per recipient, resource, anchor date and stage; existing notices remain intact.
ALTER TABLE notifications ADD COLUMN dedup_key varchar(200);
ALTER TABLE notifications ADD CONSTRAINT notifications_dedup_key_uq UNIQUE(dedup_key);
CREATE INDEX invoices_due_issued_idx ON invoices(due_date,id) WHERE issue_state='ISSUED';
