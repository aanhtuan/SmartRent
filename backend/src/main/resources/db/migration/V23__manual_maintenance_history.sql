-- Human classification is independent from provider classification metadata.
ALTER TABLE maintenance_requests DROP CONSTRAINT maintenance_requests_check1;
ALTER TABLE maintenance_requests ADD CONSTRAINT maintenance_metadata_consistent_ck CHECK (
 (ai_classification_status IN ('CLASSIFIED','NEEDS_INFORMATION') AND category IS NOT NULL AND priority IS NOT NULL AND ai_summary IS NOT NULL AND ai_confidence IS NOT NULL)
 OR (ai_classification_status='NOT_REQUESTED' AND ai_summary IS NULL AND ai_confidence IS NULL AND ((category IS NULL AND priority IS NULL) OR (category IS NOT NULL AND priority IS NOT NULL)))
 OR (ai_classification_status IN ('UNAVAILABLE','INVALID') AND category IS NULL AND priority IS NULL AND ai_summary IS NULL AND ai_confidence IS NULL));
ALTER TABLE maintenance_requests DROP CONSTRAINT maintenance_requests_category_check;
ALTER TABLE maintenance_requests ADD CONSTRAINT maintenance_requests_category_check CHECK(category IN ('ELECTRICITY','PLUMBING','INTERNET','AIR_CONDITIONER','FURNITURE','CLEANING','NOISE','SECURITY','OTHER'));
CREATE TABLE maintenance_status_history (
 id uuid PRIMARY KEY, request_id uuid NOT NULL REFERENCES maintenance_requests(id) ON DELETE RESTRICT,
 status text NOT NULL CHECK(status IN ('PENDING','PROCESSING','COMPLETED','CANCELLED')),
 actor_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
 reason varchar(500), created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CHECK(status<>'CANCELLED' OR (reason IS NOT NULL AND length(btrim(reason))>0))
);
CREATE INDEX maintenance_history_request_idx ON maintenance_status_history(request_id,created_at,id);
GRANT SELECT,INSERT ON maintenance_status_history TO "${applicationRole}";
