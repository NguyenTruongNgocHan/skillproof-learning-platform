CREATE TABLE issuer_application (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  submitted_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('DRAFT','PENDING','APPROVED','REJECTED','SUSPENDED')),
  decision_reason text, reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, submitted_at timestamptz, decided_at timestamptz,
  UNIQUE(id,organization_id)
);
CREATE TABLE issuer_application_evidence (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), application_id uuid NOT NULL REFERENCES issuer_application(id) ON DELETE CASCADE,
  media_asset_id uuid NOT NULL REFERENCES media_asset(id) ON DELETE RESTRICT, evidence_type varchar(40) NOT NULL, UNIQUE(application_id,media_asset_id,evidence_type)
);
CREATE TABLE issuer_application_course_version (
  application_id uuid NOT NULL REFERENCES issuer_application(id) ON DELETE CASCADE, course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE RESTRICT,
  PRIMARY KEY(application_id,course_version_id)
);
CREATE TABLE issuer_wallet (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), application_id uuid NOT NULL REFERENCES issuer_application(id) ON DELETE CASCADE,
  chain_id varchar(80) NOT NULL, wallet_address varchar(100) NOT NULL, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','VERIFIED','REVOKED')),
  challenge_hash varchar(128), challenge_expires_at timestamptz, verified_at timestamptz, UNIQUE(chain_id,wallet_address)
);
CREATE TABLE certification_program (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE RESTRICT,
  course_version_id uuid NOT NULL UNIQUE REFERENCES course_version(id) ON DELETE RESTRICT, author_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  issuer_application_id uuid NOT NULL REFERENCES issuer_application(id) ON DELETE RESTRICT,
  status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_ADMIN','APPROVED','REJECTED','SUSPENDED')),
  credential_template jsonb NOT NULL DEFAULT '{}', policy_hash char(64), requested_at timestamptz, reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  decision_reason text, approved_at timestamptz, UNIQUE(id,course_version_id)
);
CREATE TABLE certificate_eligibility (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), certification_program_id uuid NOT NULL REFERENCES certification_program(id) ON DELETE RESTRICT,
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT, assessment_attempt_id uuid REFERENCES assessment_attempt(id) ON DELETE RESTRICT,
  status varchar(16) NOT NULL CHECK(status IN ('ELIGIBLE','INELIGIBLE','ISSUED','EXPIRED')), evaluated_at timestamptz NOT NULL DEFAULT now(), reason text,
  UNIQUE(certification_program_id,enrollment_id)
);
CREATE TABLE certificate (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), certification_program_id uuid NOT NULL REFERENCES certification_program(id) ON DELETE RESTRICT,
  learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT,
  credential_id varchar(200) NOT NULL UNIQUE, status varchar(16) NOT NULL DEFAULT 'ISSUED' CHECK(status IN ('ISSUED','REVOKED','EXPIRED')),
  issued_at timestamptz NOT NULL DEFAULT now(), revoked_at timestamptz, revoke_reason text, credential_hash char(64) NOT NULL, metadata_uri varchar(1000), UNIQUE(certification_program_id,enrollment_id)
);
CREATE TABLE certificate_chain_operation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), certificate_id uuid NOT NULL REFERENCES certificate(id) ON DELETE RESTRICT,
  issuer_wallet_id uuid NOT NULL REFERENCES issuer_wallet(id) ON DELETE RESTRICT, initiated_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  operation_type varchar(16) NOT NULL CHECK(operation_type IN ('ISSUE','REVOKE','SYNC')), status varchar(16) NOT NULL DEFAULT 'QUEUED' CHECK(status IN ('QUEUED','SUBMITTED','CONFIRMED','FAILED')),
  chain_id varchar(80) NOT NULL, contract_address varchar(100), transaction_hash varchar(160), token_id varchar(160), attempts integer NOT NULL DEFAULT 0,
  last_error text, created_at timestamptz NOT NULL DEFAULT now(), submitted_at timestamptz, confirmed_at timestamptz, UNIQUE(chain_id,transaction_hash)
);
CREATE TABLE certificate_provenance (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), certificate_id uuid NOT NULL UNIQUE REFERENCES certificate(id) ON DELETE RESTRICT,
  chain_operation_id uuid REFERENCES certificate_chain_operation(id) ON DELETE SET NULL, credential_hash char(64) NOT NULL,
  chain_id varchar(80), contract_address varchar(100), token_id varchar(160), metadata_uri varchar(1000), anchored_at timestamptz
);
