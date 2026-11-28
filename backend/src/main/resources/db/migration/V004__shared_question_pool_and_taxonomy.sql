CREATE TABLE skill_domain (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), code varchar(80) NOT NULL UNIQUE, name varchar(160) NOT NULL, description text, active boolean NOT NULL DEFAULT true
);
CREATE TABLE skill (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), domain_id uuid NOT NULL REFERENCES skill_domain(id) ON DELETE RESTRICT,
  code varchar(100) NOT NULL UNIQUE, name varchar(160) NOT NULL, description text, active boolean NOT NULL DEFAULT true
);
CREATE TABLE question_bank (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), singleton_key boolean NOT NULL DEFAULT true UNIQUE CHECK(singleton_key), name varchar(120) NOT NULL DEFAULT 'Shared Question Pool'
);
INSERT INTO question_bank(singleton_key,name) VALUES(true,'Shared Question Pool');
CREATE TABLE question (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), bank_id uuid NOT NULL REFERENCES question_bank(id) ON DELETE RESTRICT,
  created_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','APPROVED','REJECTED','ARCHIVED')),
  visibility varchar(16) NOT NULL DEFAULT 'PRIVATE' CHECK(visibility IN ('PRIVATE','PUBLIC')), created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(id,bank_id)
);
CREATE TABLE question_version (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), question_id uuid NOT NULL REFERENCES question(id) ON DELETE RESTRICT,
  version_no integer NOT NULL CHECK(version_no>0), stem text NOT NULL CHECK(length(btrim(stem))>0), explanation text,
  difficulty varchar(16) NOT NULL CHECK(difficulty IN ('VERY_EASY','EASY','MEDIUM','HARD','VERY_HARD')),
  status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','APPROVED','REJECTED','ARCHIVED')),
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(question_id,version_no), UNIQUE(id,question_id)
);
CREATE TABLE question_option (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT,
  position integer NOT NULL CHECK(position>0), body text NOT NULL CHECK(length(btrim(body))>0), is_correct boolean NOT NULL DEFAULT false,
  UNIQUE(question_version_id,position), UNIQUE(id,question_version_id)
);
CREATE TABLE question_version_skill (
  question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT,
  skill_id uuid NOT NULL REFERENCES skill(id) ON DELETE RESTRICT, weight numeric(5,2) NOT NULL DEFAULT 1 CHECK(weight>0), PRIMARY KEY(question_version_id,skill_id)
);
CREATE TABLE question_version_media (
  question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT, media_asset_id uuid NOT NULL REFERENCES media_asset(id) ON DELETE RESTRICT,
  usage_type varchar(24) NOT NULL DEFAULT 'PROMPT', PRIMARY KEY(question_version_id,media_asset_id,usage_type)
);
CREATE TABLE question_contribution (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), contributor_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  source_type varchar(24) NOT NULL CHECK(source_type IN ('DIRECT','COURSE_QUIZ','COMMUNITY_QUIZ','LEARNER_RESOURCE')),
  source_id uuid, requested_visibility varchar(16) NOT NULL CHECK(requested_visibility IN ('PRIVATE','PUBLIC')),
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED','WITHDRAWN')),
  reviewer_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, decision_reason text, submitted_at timestamptz NOT NULL DEFAULT now(), decided_at timestamptz
);
CREATE TABLE question_contribution_item (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), contribution_id uuid NOT NULL REFERENCES question_contribution(id) ON DELETE CASCADE,
  question_id uuid REFERENCES question(id) ON DELETE SET NULL, proposed_stem text NOT NULL, proposed_explanation text,
  difficulty varchar(16) NOT NULL CHECK(difficulty IN ('VERY_EASY','EASY','MEDIUM','HARD','VERY_HARD')), proposed_options jsonb NOT NULL,
  approved_question_version_id uuid REFERENCES question_version(id) ON DELETE SET NULL, UNIQUE(contribution_id,approved_question_version_id)
);
CREATE TABLE question_review_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), contribution_id uuid NOT NULL REFERENCES question_contribution(id) ON DELETE CASCADE,
  reviewer_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, decision varchar(16) NOT NULL CHECK(decision IN ('APPROVED','REJECTED')),
  reason text, occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_question_status_visibility ON question(status,visibility);
CREATE INDEX ix_question_version_difficulty ON question_version(difficulty,status);
CREATE INDEX ix_question_contribution_queue ON question_contribution(status,submitted_at);

CREATE TABLE question_contribution_skill (
  contribution_item_id uuid NOT NULL REFERENCES question_contribution_item(id) ON DELETE CASCADE, skill_id uuid NOT NULL REFERENCES skill(id) ON DELETE RESTRICT, PRIMARY KEY(contribution_item_id,skill_id)
);

ALTER TABLE lesson_quiz_question ADD CONSTRAINT fk_lesson_quiz_question_version FOREIGN KEY(question_version_id) REFERENCES question_version(id) ON DELETE RESTRICT;
ALTER TABLE assessment_question ADD CONSTRAINT fk_assessment_question_version FOREIGN KEY(question_version_id) REFERENCES question_version(id) ON DELETE RESTRICT;
ALTER TABLE assessment_attempt_question ADD CONSTRAINT fk_attempt_question_version FOREIGN KEY(question_version_id) REFERENCES question_version(id) ON DELETE RESTRICT;

ALTER TABLE lesson_quiz_attempt_answer ADD CONSTRAINT fk_lesson_quiz_attempt_question_version FOREIGN KEY(question_version_id) REFERENCES question_version(id) ON DELETE RESTRICT;
