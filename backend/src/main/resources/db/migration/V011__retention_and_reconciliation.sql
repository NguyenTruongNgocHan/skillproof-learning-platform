CREATE TABLE data_retention_policy (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), data_category varchar(64) NOT NULL UNIQUE,
  retention_days integer CHECK(retention_days IS NULL OR retention_days>0), action varchar(16) NOT NULL CHECK(action IN ('DELETE','ANONYMIZE','ARCHIVE')),
  enabled boolean NOT NULL DEFAULT true, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE data_retention_execution (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), policy_id uuid NOT NULL REFERENCES data_retention_policy(id) ON DELETE RESTRICT,
  started_at timestamptz NOT NULL DEFAULT now(), finished_at timestamptz, rows_affected bigint NOT NULL DEFAULT 0 CHECK(rows_affected>=0),
  status varchar(16) NOT NULL DEFAULT 'RUNNING' CHECK(status IN ('RUNNING','SUCCEEDED','FAILED')), error_summary text
);
CREATE TABLE external_reconciliation_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), provider varchar(24) NOT NULL CHECK(provider IN ('PAYMENT','BLOCKCHAIN','OBJECT_STORAGE')),
  external_reference varchar(200), local_entity_type varchar(64) NOT NULL, local_entity_id uuid,
  status varchar(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','MATCHED','MISMATCH','RESOLVED')),
  external_snapshot jsonb NOT NULL DEFAULT '{}', resolution text, detected_at timestamptz NOT NULL DEFAULT now(), resolved_at timestamptz
);
CREATE INDEX ix_reconciliation_open ON external_reconciliation_event(provider,status,detected_at);
