CREATE TABLE room_listings (
 room_id uuid PRIMARY KEY REFERENCES rooms(id) ON DELETE RESTRICT,
 published boolean NOT NULL DEFAULT false, title varchar(200) NOT NULL,
 deposit_amount bigint NOT NULL CHECK(deposit_amount>=0),
 room_type varchar(80) NOT NULL, amenities varchar(1000) NOT NULL, rules varchar(2000) NOT NULL,
 contact varchar(300) NOT NULL, max_occupants integer NOT NULL CHECK(max_occupants BETWEEN 1 AND 50),
 electricity_rate bigint NOT NULL CHECK(electricity_rate>=0),water_rate bigint NOT NULL CHECK(water_rate>=0),
 revision bigint NOT NULL DEFAULT 0 CHECK(revision>=0), updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX room_listings_published_idx ON room_listings(room_id) WHERE published;
CREATE TABLE rental_enquiries (
 id uuid PRIMARY KEY,room_id uuid NOT NULL REFERENCES rooms(id) ON DELETE RESTRICT,
 applicant_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 kind text NOT NULL CHECK(kind IN ('VIEWING','RENTAL')),
 status text NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','NEEDS_INFORMATION','CONFIRMED','COMPLETED','NO_SHOW','ACCEPTED','REJECTED','CANCELLED','CONVERTED')),
 proposed_at timestamptz,desired_start date,occupants integer CHECK(occupants BETWEEN 1 AND 50),
 message varchar(2000) NOT NULL,response varchar(2000),revision bigint NOT NULL DEFAULT 0,
 submission_key uuid NOT NULL,created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,UNIQUE(applicant_id,submission_key),
 CHECK((kind='VIEWING' AND proposed_at IS NOT NULL) OR (kind='RENTAL' AND desired_start IS NOT NULL AND occupants IS NOT NULL))
);
CREATE INDEX rental_enquiries_room_idx ON rental_enquiries(room_id,created_at DESC);
CREATE INDEX rental_enquiries_applicant_idx ON rental_enquiries(applicant_id,created_at DESC);
CREATE TABLE rental_enquiry_history (
 id uuid PRIMARY KEY,enquiry_id uuid NOT NULL REFERENCES rental_enquiries(id) ON DELETE RESTRICT,
 actor_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,status text NOT NULL,
 response varchar(2000),created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX rental_enquiry_history_enquiry_idx ON rental_enquiry_history(enquiry_id,created_at);
GRANT SELECT,INSERT,UPDATE ON room_listings,rental_enquiries,rental_enquiry_history TO "${applicationRole}";
