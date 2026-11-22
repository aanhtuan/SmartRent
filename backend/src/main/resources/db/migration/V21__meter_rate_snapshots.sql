-- Existing amounts remain intact; unknown historical rates and recorder stay NULL.
ALTER TABLE meter_readings ADD COLUMN electricity_rate numeric(12,2) CHECK(electricity_rate>=0),
 ADD COLUMN water_rate numeric(12,2) CHECK(water_rate>=0),
 ADD COLUMN internet_fee numeric(12,2) CHECK(internet_fee>=0),
 ADD COLUMN garbage_fee numeric(12,2) CHECK(garbage_fee>=0),
 ADD COLUMN other_fees numeric(12,2) CHECK(other_fees>=0),
 ADD COLUMN recorded_by uuid REFERENCES users(id) ON DELETE RESTRICT;
CREATE INDEX meter_readings_recorder_idx ON meter_readings(recorded_by);
