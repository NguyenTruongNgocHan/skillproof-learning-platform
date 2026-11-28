CREATE TABLE community_content (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), author_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  linked_library_resource_id uuid REFERENCES library_resource(id) ON DELETE SET NULL, content_type varchar(24) NOT NULL CHECK(content_type IN ('PRACTICE','ARTICLE','DISCUSSION','QUIZ')),
  title varchar(200) NOT NULL, visibility varchar(16) NOT NULL DEFAULT 'PUBLIC' CHECK(visibility IN ('PUBLIC','PRIVATE','INVITE_ONLY','PAID')),
  status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','HIDDEN','ARCHIVED')),
  access_price_minor bigint NOT NULL DEFAULT 0 CHECK(access_price_minor>=0), created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz
);
CREATE TABLE community_content_revision (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE CASCADE,
  revision_no integer NOT NULL CHECK(revision_no>0), editor_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, body text NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','APPROVED','REJECTED')), created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(content_id,revision_no), UNIQUE(id,content_id)
);
CREATE TABLE community_revision_question (
  revision_id uuid NOT NULL REFERENCES community_content_revision(id) ON DELETE CASCADE, question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT,
  position integer NOT NULL CHECK(position>0), points numeric(8,2) NOT NULL DEFAULT 1 CHECK(points>0), PRIMARY KEY(revision_id,question_version_id), UNIQUE(revision_id,position)
);
CREATE TABLE community_attempt (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE RESTRICT,
  revision_id uuid NOT NULL REFERENCES community_content_revision(id) ON DELETE RESTRICT, learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  status varchar(16) NOT NULL DEFAULT 'IN_PROGRESS' CHECK(status IN ('IN_PROGRESS','SUBMITTED','GRADED')), score_percent numeric(5,2) CHECK(score_percent BETWEEN 0 AND 100), started_at timestamptz NOT NULL DEFAULT now(), submitted_at timestamptz
);
CREATE TABLE community_attempt_answer (
  attempt_id uuid NOT NULL REFERENCES community_attempt(id) ON DELETE CASCADE, question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT,
  answer_snapshot jsonb NOT NULL DEFAULT '{}', is_correct boolean, answered_at timestamptz, PRIMARY KEY(attempt_id,question_version_id)
);
CREATE TABLE community_content_media (
  content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE CASCADE, media_asset_id uuid NOT NULL REFERENCES media_asset(id) ON DELETE RESTRICT,
  usage_type varchar(24) NOT NULL DEFAULT 'ATTACHMENT', position integer NOT NULL DEFAULT 1 CHECK(position>0), PRIMARY KEY(content_id,media_asset_id,usage_type)
);
CREATE TABLE community_review (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE CASCADE,
  reviewer_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, rating smallint CHECK(rating BETWEEN 1 AND 5), body text, status varchar(16) NOT NULL DEFAULT 'VISIBLE' CHECK(status IN ('VISIBLE','HIDDEN','REMOVED')),
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(content_id,reviewer_user_id)
);
CREATE TABLE community_comment (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE CASCADE,
  author_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, parent_comment_id uuid REFERENCES community_comment(id) ON DELETE CASCADE,
  body text NOT NULL CHECK(length(btrim(body))>0), status varchar(16) NOT NULL DEFAULT 'VISIBLE' CHECK(status IN ('VISIBLE','HIDDEN','REMOVED')), created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE community_report (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid REFERENCES community_content(id) ON DELETE CASCADE,
  review_id uuid REFERENCES community_review(id) ON DELETE CASCADE, reporter_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  moderator_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, reason_code varchar(40) NOT NULL, status varchar(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','RESOLVED','DISMISSED')),
  resolution text, created_at timestamptz NOT NULL DEFAULT now(), resolved_at timestamptz, CHECK(num_nonnulls(content_id,review_id)=1)
);

ALTER TABLE payment_order DROP CONSTRAINT ck_payment_order_single_product;
ALTER TABLE payment_order ADD COLUMN community_content_id uuid REFERENCES community_content(id) ON DELETE RESTRICT;
ALTER TABLE payment_order ADD CONSTRAINT ck_payment_order_single_product CHECK(num_nonnulls(course_version_id,community_content_id)=1);
ALTER TABLE payment_order DROP CONSTRAINT ck_payment_order_type;
ALTER TABLE payment_order ADD CONSTRAINT ck_payment_order_type CHECK(order_type IN ('COURSE_ACCESS','CERTIFICATE_FEE','COMMUNITY_ACCESS'));
ALTER TABLE payment_order ADD CONSTRAINT ck_payment_order_product_type CHECK((order_type IN ('COURSE_ACCESS','CERTIFICATE_FEE') AND course_version_id IS NOT NULL AND community_content_id IS NULL) OR (order_type='COMMUNITY_ACCESS' AND community_content_id IS NOT NULL AND course_version_id IS NULL));
ALTER TABLE learner_access_invitation ADD COLUMN community_content_id uuid REFERENCES community_content(id) ON DELETE CASCADE;
ALTER TABLE learner_access_invitation DROP CONSTRAINT ck_access_invitation_one_target;
ALTER TABLE learner_access_invitation ADD CONSTRAINT ck_access_invitation_one_target CHECK(num_nonnulls(course_version_id,library_resource_id,community_content_id)=1);
CREATE TABLE community_access_request (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), content_id uuid NOT NULL REFERENCES community_content(id) ON DELETE CASCADE,
  learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
  reviewer_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, reason text, requested_at timestamptz NOT NULL DEFAULT now(), decided_at timestamptz, UNIQUE(content_id,learner_id)
);
