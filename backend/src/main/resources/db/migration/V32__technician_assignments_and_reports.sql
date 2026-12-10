ALTER TABLE users DROP CONSTRAINT users_role_ck;
ALTER TABLE users ADD CONSTRAINT users_role_ck CHECK (role IN ('LANDLORD','TENANT','TECHNICIAN'));

CREATE TABLE maintenance_technicians (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL UNIQUE REFERENCES users(id) ON DELETE RESTRICT,
  landlord_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  full_name varchar(200) NOT NULL CHECK (length(btrim(full_name)) > 0),
  phone_number varchar(30),
  is_active boolean NOT NULL DEFAULT true,
  revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0),
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX maintenance_technicians_landlord_idx ON maintenance_technicians(landlord_id,created_at,id);

CREATE TABLE maintenance_assignments (
  id uuid PRIMARY KEY,
  request_id uuid NOT NULL REFERENCES maintenance_requests(id) ON DELETE RESTRICT,
  technician_id uuid NOT NULL REFERENCES maintenance_technicians(id) ON DELETE RESTRICT,
  instructions varchar(2000) NOT NULL CHECK (length(btrim(instructions)) > 0),
  assigned_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
  ended_at timestamptz
);
CREATE UNIQUE INDEX maintenance_assignments_current_idx ON maintenance_assignments(request_id) WHERE ended_at IS NULL;
CREATE INDEX maintenance_assignments_technician_idx ON maintenance_assignments(technician_id,request_id) WHERE ended_at IS NULL;
CREATE INDEX maintenance_assignments_assigned_by_idx ON maintenance_assignments(assigned_by);

CREATE TABLE maintenance_work_reports (
  id uuid PRIMARY KEY,
  assignment_id uuid NOT NULL REFERENCES maintenance_assignments(id) ON DELETE RESTRICT,
  author_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  kind varchar(20) NOT NULL CHECK (kind IN ('PROGRESS','RESULT')),
  description varchar(2000) NOT NULL CHECK (length(btrim(description)) > 0),
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX maintenance_work_reports_assignment_idx ON maintenance_work_reports(assignment_id,created_at,id);
CREATE INDEX maintenance_work_reports_author_idx ON maintenance_work_reports(author_id);

CREATE TABLE maintenance_report_reviews (
  report_id uuid PRIMARY KEY REFERENCES maintenance_work_reports(id) ON DELETE RESTRICT,
  reviewer_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  decision varchar(20) NOT NULL CHECK (decision IN ('APPROVED','REJECTED')),
  reason varchar(1000) NOT NULL CHECK (length(btrim(reason)) > 0),
  created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX maintenance_report_reviews_reviewer_idx ON maintenance_report_reviews(reviewer_id);

-- Immutable command receipts also cover lost-response retries after reassignment/closure.
CREATE TABLE maintenance_technician_commands (
  actor_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  submission_key uuid NOT NULL,
  request_digest varchar(64) NOT NULL,
  result_id uuid NOT NULL,
  PRIMARY KEY(actor_id,submission_key)
);
GRANT SELECT,INSERT,UPDATE ON maintenance_technicians,maintenance_assignments TO "${applicationRole}";
GRANT SELECT,INSERT ON maintenance_work_reports,maintenance_report_reviews,maintenance_technician_commands TO "${applicationRole}";

CREATE TABLE maintenance_report_media (
  report_id uuid NOT NULL REFERENCES maintenance_work_reports(id) ON DELETE RESTRICT,
  media_id uuid NOT NULL REFERENCES media_files(id) ON DELETE RESTRICT,
  PRIMARY KEY(report_id,media_id)
);
CREATE INDEX maintenance_report_media_media_idx ON maintenance_report_media(media_id);
GRANT SELECT,INSERT ON maintenance_report_media TO "${applicationRole}";

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK(type IN (
 'MAINTENANCE_CREATED','MAINTENANCE_UPDATED','PAYMENT_REMINDER','PAYMENT_UPDATED','CONTRACT_EVENT',
 'CASE_UPDATED','UTILITY_USAGE_ALERT','TECHNICIAN_ASSIGNED','TECHNICIAN_UNASSIGNED','TECHNICIAN_REPORT',
 'TECHNICIAN_REPORT_APPROVED','TECHNICIAN_REPORT_REJECTED'));
