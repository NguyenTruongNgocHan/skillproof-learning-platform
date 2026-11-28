CREATE TABLE course_version_review (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE CASCADE,
  reviewer_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  decision varchar(16) NOT NULL CHECK(decision IN ('APPROVED','REJECTED')), reason text, decided_at timestamptz NOT NULL DEFAULT now(), UNIQUE(course_version_id)
);
CREATE TABLE library_resource_review (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), library_resource_id uuid NOT NULL REFERENCES library_resource(id) ON DELETE CASCADE,
  reviewer_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  decision varchar(16) NOT NULL CHECK(decision IN ('APPROVED','REJECTED')), reason text, decided_at timestamptz NOT NULL DEFAULT now(), UNIQUE(library_resource_id)
);
CREATE TABLE community_content_review (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), revision_id uuid NOT NULL REFERENCES community_content_revision(id) ON DELETE CASCADE,
  reviewer_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  decision varchar(16) NOT NULL CHECK(decision IN ('APPROVED','REJECTED')), reason text, decided_at timestamptz NOT NULL DEFAULT now(), UNIQUE(revision_id)
);
CREATE TABLE community_content_invitation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE CASCADE,
  invited_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, invitee_email varchar(320) NOT NULL,
  token_hash varchar(128) NOT NULL UNIQUE, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','DECLINED','REVOKED','EXPIRED')),
  expires_at timestamptz NOT NULL, accepted_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE payment_refund (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), payment_transaction_id uuid NOT NULL REFERENCES payment_transaction(id) ON DELETE RESTRICT,
  provider_refund_id varchar(160), amount_minor bigint NOT NULL CHECK(amount_minor>0), status varchar(16) NOT NULL DEFAULT 'REQUESTED' CHECK(status IN ('REQUESTED','SUCCEEDED','FAILED')),
  reason text, requested_at timestamptz NOT NULL DEFAULT now(), settled_at timestamptz, UNIQUE(provider_refund_id)
);
CREATE TABLE recommendation_run (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  model_version varchar(80) NOT NULL, input_snapshot_hash char(64) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), expires_at timestamptz
);
CREATE TABLE recommendation_item (
  run_id uuid NOT NULL REFERENCES recommendation_run(id) ON DELETE CASCADE, position integer NOT NULL CHECK(position>0),
  course_id uuid REFERENCES course(id) ON DELETE CASCADE, library_resource_id uuid REFERENCES library_resource(id) ON DELETE CASCADE,
  score numeric(10,6) NOT NULL, explanation jsonb NOT NULL DEFAULT '{}', PRIMARY KEY(run_id,position),
  CHECK(num_nonnulls(course_id,library_resource_id)=1)
);
CREATE TABLE marketing_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  event_type varchar(40) NOT NULL, source_type varchar(32) NOT NULL, source_id uuid, payload jsonb NOT NULL DEFAULT '{}', occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_course_version_review_queue ON course_version(status,created_at);
CREATE INDEX ix_library_review_queue ON library_resource(status,created_at);
CREATE INDEX ix_community_review_queue ON community_content_revision(status,created_at);
