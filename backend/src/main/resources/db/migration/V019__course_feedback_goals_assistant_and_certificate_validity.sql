-- Learner-facing course engagement, measurable learning goals, assistant history,
-- mandatory lesson work and certificate validity.

ALTER TABLE assignment
  ADD COLUMN required_for_completion boolean NOT NULL DEFAULT false;

ALTER TABLE lesson_quiz
  ADD COLUMN required_for_completion boolean NOT NULL DEFAULT true;

CREATE TABLE course_bookmark (
  learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  course_id uuid NOT NULL REFERENCES course(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (learner_id, course_id)
);
CREATE INDEX ix_course_bookmark_course ON course_bookmark(course_id, created_at DESC);

CREATE TABLE course_review (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  course_id uuid NOT NULL REFERENCES course(id) ON DELETE CASCADE,
  learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT,
  rating smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
  body text CHECK (body IS NULL OR length(btrim(body)) <= 4000),
  moderation_status varchar(16) NOT NULL DEFAULT 'VISIBLE'
    CHECK (moderation_status IN ('VISIBLE','HIDDEN','REMOVED')),
  moderated_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  moderation_reason text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz,
  UNIQUE (id, course_id)
);
CREATE INDEX ix_course_review_public ON course_review(course_id, created_at DESC)
  WHERE deleted_at IS NULL AND moderation_status='VISIBLE';
CREATE UNIQUE INDEX uq_course_review_active_learner
  ON course_review(course_id, learner_id) WHERE deleted_at IS NULL;

CREATE TABLE course_comment (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  course_id uuid NOT NULL REFERENCES course(id) ON DELETE CASCADE,
  author_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  parent_comment_id uuid,
  body text NOT NULL CHECK (length(btrim(body)) BETWEEN 1 AND 4000),
  moderation_status varchar(16) NOT NULL DEFAULT 'VISIBLE'
    CHECK (moderation_status IN ('VISIBLE','HIDDEN','REMOVED')),
  moderated_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  moderation_reason text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz,
  UNIQUE (id, course_id),
  CONSTRAINT fk_course_comment_parent_same_course
    FOREIGN KEY (parent_comment_id, course_id)
    REFERENCES course_comment(id, course_id) ON DELETE CASCADE
);
CREATE INDEX ix_course_comment_thread ON course_comment(course_id, parent_comment_id, created_at)
  WHERE deleted_at IS NULL AND moderation_status='VISIBLE';

CREATE TABLE course_feedback_report (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  course_id uuid NOT NULL REFERENCES course(id) ON DELETE CASCADE,
  reporter_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  target_type varchar(16) NOT NULL CHECK (target_type IN ('COURSE','REVIEW','COMMENT')),
  review_id uuid,
  comment_id uuid,
  reason_code varchar(40) NOT NULL,
  details text CHECK (details IS NULL OR length(btrim(details)) <= 2000),
  status varchar(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','RESOLVED','REJECTED')),
  reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  decision_reason text,
  created_at timestamptz NOT NULL DEFAULT now(),
  decided_at timestamptz,
  CHECK (
    (target_type='COURSE' AND review_id IS NULL AND comment_id IS NULL) OR
    (target_type='REVIEW' AND review_id IS NOT NULL AND comment_id IS NULL) OR
    (target_type='COMMENT' AND review_id IS NULL AND comment_id IS NOT NULL)
  ),
  FOREIGN KEY (review_id, course_id) REFERENCES course_review(id, course_id) ON DELETE CASCADE,
  FOREIGN KEY (comment_id, course_id) REFERENCES course_comment(id, course_id) ON DELETE CASCADE
);
CREATE INDEX ix_course_feedback_report_queue ON course_feedback_report(status, created_at);
CREATE UNIQUE INDEX uq_course_feedback_report_open_per_actor
  ON course_feedback_report(reporter_user_id, target_type, coalesce(review_id, comment_id, course_id))
  WHERE status='OPEN';

CREATE TABLE learner_learning_goal (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  skill_id uuid REFERENCES skill(id) ON DELETE RESTRICT,
  title varchar(160) NOT NULL CHECK (length(btrim(title)) BETWEEN 2 AND 160),
  current_proficiency numeric(5,2) CHECK (current_proficiency BETWEEN 0 AND 100),
  target_proficiency numeric(5,2) CHECK (target_proficiency BETWEEN 0 AND 100),
  target_date date,
  weekly_goal_minutes integer CHECK (weekly_goal_minutes IS NULL OR weekly_goal_minutes BETWEEN 0 AND 10080),
  is_primary boolean NOT NULL DEFAULT false,
  status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','PAUSED','COMPLETED','ARCHIVED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK (target_proficiency IS NULL OR current_proficiency IS NULL OR target_proficiency >= current_proficiency)
);
CREATE UNIQUE INDEX uq_learner_learning_goal_primary
  ON learner_learning_goal(user_id) WHERE is_primary AND status='ACTIVE';
CREATE INDEX ix_learner_learning_goal_active ON learner_learning_goal(user_id, status, target_date);

CREATE TABLE assistant_conversation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  title varchar(180),
  status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','ARCHIVED','DELETED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (id, user_id)
);
CREATE INDEX ix_assistant_conversation_owner ON assistant_conversation(user_id, updated_at DESC);

CREATE TABLE assistant_message (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  conversation_id uuid NOT NULL REFERENCES assistant_conversation(id) ON DELETE CASCADE,
  sequence_no integer NOT NULL CHECK (sequence_no > 0),
  role varchar(12) NOT NULL CHECK (role IN ('USER','ASSISTANT')),
  content text NOT NULL CHECK (length(btrim(content)) BETWEEN 1 AND 12000),
  model_version varchar(120),
  source_snapshot jsonb NOT NULL DEFAULT '[]'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (conversation_id, sequence_no)
);
CREATE INDEX ix_assistant_message_history ON assistant_message(conversation_id, sequence_no);

ALTER TABLE certification_program
  ADD COLUMN validity_days integer CHECK (validity_days IS NULL OR validity_days BETWEEN 1 AND 36500);
ALTER TABLE certificate ADD COLUMN expires_at timestamptz;

-- Snapshot the separate certificate eligibility deadline at enrollment. If the
-- organizer leaves it blank, it follows the course learning deadline.
CREATE OR REPLACE FUNCTION populate_enrollment_deadlines() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE learning_days integer;
DECLARE cert_days integer;
BEGIN
  NEW.enrolled_at := COALESCE(NEW.enrolled_at, now());
  SELECT learning_duration_days, certification_deadline_days
    INTO learning_days, cert_days
    FROM course_version WHERE id = NEW.course_version_id;
  IF NEW.learning_deadline_at IS NULL AND learning_days IS NOT NULL THEN
    NEW.learning_deadline_at := NEW.enrolled_at + make_interval(days => learning_days);
  END IF;
  IF NEW.certification_deadline_at IS NULL THEN
    IF cert_days IS NOT NULL THEN
      NEW.certification_deadline_at := NEW.enrolled_at + make_interval(days => cert_days);
    ELSE
      NEW.certification_deadline_at := NEW.learning_deadline_at;
    END IF;
  END IF;
  RETURN NEW;
END $$;

UPDATE enrollment e
SET certification_deadline_at = COALESCE(
  e.certification_deadline_at,
  CASE WHEN cv.certification_deadline_days IS NOT NULL
    THEN e.enrolled_at + make_interval(days => cv.certification_deadline_days)
    ELSE e.learning_deadline_at END
)
FROM course_version cv
WHERE cv.id = e.course_version_id AND e.certification_deadline_at IS NULL;

CREATE OR REPLACE FUNCTION set_certificate_expiry_from_program() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE validity integer;
BEGIN
  SELECT validity_days INTO validity FROM certification_program WHERE id = NEW.certification_program_id;
  IF validity IS NOT NULL AND NEW.expires_at IS NULL THEN
    NEW.expires_at := NEW.issued_at + make_interval(days => validity);
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_certificate_expiry_from_program
  BEFORE INSERT ON certificate FOR EACH ROW EXECUTE FUNCTION set_certificate_expiry_from_program();

CREATE TRIGGER trg_course_review_updated BEFORE UPDATE ON course_review
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_course_comment_updated BEFORE UPDATE ON course_comment
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_learner_learning_goal_updated BEFORE UPDATE ON learner_learning_goal
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_assistant_conversation_updated BEFORE UPDATE ON assistant_conversation
  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
