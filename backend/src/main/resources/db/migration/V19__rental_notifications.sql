ALTER TABLE notifications ADD COLUMN invoice_id uuid REFERENCES invoices(id) ON DELETE RESTRICT,
 ADD COLUMN rental_enquiry_id uuid REFERENCES rental_enquiries(id) ON DELETE RESTRICT;
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK(type IN ('MAINTENANCE_CREATED','MAINTENANCE_UPDATED','PAYMENT_REMINDER','PAYMENT_UPDATED','CONTRACT_EVENT','RENTAL_ENQUIRY'));
ALTER TABLE notifications DROP CONSTRAINT notifications_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_one_source_ck CHECK(num_nonnulls(maintenance_request_id,payment_id,contract_id,invoice_id,rental_enquiry_id)=1);
CREATE INDEX notifications_invoice_idx ON notifications(invoice_id);
CREATE INDEX notifications_enquiry_idx ON notifications(rental_enquiry_id);
