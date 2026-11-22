-- Preserve unknown historical agreements as NULL; never invent terms or due-day rules.
ALTER TABLE contracts ADD COLUMN payment_day integer CHECK(payment_day BETWEEN 1 AND 31),
 ADD COLUMN terms varchar(5000);
