-- Add the tenant-owned utility alert without rewriting prior migrations or stored history.
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK(type IN
 ('MAINTENANCE_CREATED','MAINTENANCE_UPDATED','PAYMENT_REMINDER','PAYMENT_UPDATED','CONTRACT_EVENT','CASE_UPDATED','UTILITY_USAGE_ALERT'));
