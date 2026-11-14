-- Fresh database only. Feature: credential_program_lifecycle
-- Immutable, versioned display template; never rewrites a previously issued credential.
CREATE TABLE certificate_template_version(
  id uuid PRIMARY KEY,
  organization_id uuid NOT NULL REFERENCES organization(id),
  name varchar(180) NOT NULL,
  version_no integer NOT NULL CHECK(version_no > 0),
  title varchar(180) NOT NULL,
  body_text varchar(20000) NOT NULL,
  logo_media_id uuid REFERENCES media_asset(id),
  template_hash varchar(64) NOT NULL,
  created_by uuid NOT NULL REFERENCES user_account(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(organization_id, name, version_no)
);

CREATE TRIGGER certificate_template_immutable BEFORE
UPDATE
  OR DELETE ON certificate_template_version FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

-- Certification owns issuance. Blockchain adapter owns transaction delivery, never eligibility.
CREATE TABLE certificate_program_policy(
  program_id uuid PRIMARY KEY REFERENCES certification_program(id),
  issuance_mode varchar(12) NOT NULL DEFAULT 'AUTO' CHECK(issuance_mode IN('AUTO', 'MANUAL')),
  valid_days integer CHECK(
    valid_days BETWEEN 1
    AND 36500
  ),
  authorized_by uuid NOT NULL REFERENCES user_account(id),
  template_id uuid REFERENCES certificate_template_version(id),
  updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO
  certificate_program_policy(program_id, issuance_mode, authorized_by)
SELECT
  id,
  'MANUAL',
  created_by_user_id
FROM
  certification_program;

CREATE TABLE certificate_credential(
  certificate_id uuid PRIMARY KEY REFERENCES certificate(id),
  issued_by uuid NOT NULL REFERENCES user_account(id),
  expires_at timestamptz,
  template_id uuid REFERENCES certificate_template_version(id),
  canonical_payload text NOT NULL,
  credential_hash varchar(64) NOT NULL,
  schema_version varchar(40) NOT NULL DEFAULT 'skillproof.credential.v2',
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE certificate_status_event(
  id uuid PRIMARY KEY,
  certificate_id uuid NOT NULL REFERENCES certificate(id),
  action varchar(12) NOT NULL CHECK(action IN('ISSUED', 'REVOKED')),
  actor_id uuid NOT NULL REFERENCES user_account(id),
  reason varchar(1000),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(certificate_id, action)
);

CREATE TABLE credential_proof_job(
  id uuid PRIMARY KEY,
  certificate_id uuid NOT NULL REFERENCES certificate(id),
  action varchar(12) NOT NULL CHECK(action IN('ISSUE', 'REVOKE')),
  status varchar(24) NOT NULL DEFAULT 'AWAITING_SIGNATURE' CHECK(
    status IN('AWAITING_SIGNATURE', 'SUBMITTED', 'CONFIRMED', 'FAILED', 'CANCELLED')
  ),
  transaction_hash varchar(100),
  chain_id bigint,
  contract_address varchar(100),
  attempts integer NOT NULL DEFAULT 0,
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  last_error varchar(1000),
  created_at timestamptz NOT NULL DEFAULT now(),
  submitted_at timestamptz,
  block_number bigint,
  confirmed_at timestamptz,
  UNIQUE(certificate_id, action)
);

CREATE INDEX proof_job_pending ON credential_proof_job(next_attempt_at)
WHERE
  status <> 'CONFIRMED';

CREATE TRIGGER credential_snapshot_immutable BEFORE
UPDATE
  OR DELETE ON certificate_credential FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TRIGGER certificate_status_history_immutable BEFORE
UPDATE
  OR DELETE ON certificate_status_event FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TABLE certificate_auto_job(
  id uuid PRIMARY KEY,
  program_id uuid NOT NULL REFERENCES certification_program(id),
  enrollment_id uuid NOT NULL REFERENCES enrollment(id),
  attempts integer NOT NULL DEFAULT 0,
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz,
  last_error varchar(1000),
  UNIQUE(program_id, enrollment_id)
);

CREATE INDEX certificate_auto_pending ON certificate_auto_job(next_attempt_at)
WHERE
  completed_at IS NULL;


