CREATE TABLE course (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid REFERENCES organization(id) ON DELETE RESTRICT,
  created_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, slug varchar(120) NOT NULL UNIQUE,
  status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(), UNIQUE(id,organization_id)
);
ALTER TABLE organization_course_permission ADD CONSTRAINT fk_org_course_permission_course FOREIGN KEY(course_id) REFERENCES course(id) ON DELETE CASCADE;
CREATE TABLE course_version (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), course_id uuid NOT NULL REFERENCES course(id) ON DELETE RESTRICT,
  version_no integer NOT NULL CHECK(version_no>0), status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','ARCHIVED')),
  title varchar(200) NOT NULL, summary varchar(2000), description text, cover_media_asset_id uuid REFERENCES media_asset(id) ON DELETE SET NULL,
  learning_duration_days integer CHECK(learning_duration_days IS NULL OR learning_duration_days>0),
  certification_deadline_days integer CHECK(certification_deadline_days IS NULL OR certification_deadline_days>0),
  completion_min_lesson_percent numeric(5,2) NOT NULL DEFAULT 100 CHECK(completion_min_lesson_percent BETWEEN 0 AND 100),
  certificate_enabled boolean NOT NULL DEFAULT false, price_minor bigint NOT NULL DEFAULT 0 CHECK(price_minor>=0), currency char(3) NOT NULL DEFAULT 'VND',
  published_at timestamptz, created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(course_id,version_no), UNIQUE(id,course_id)
);
CREATE TABLE course_module (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE CASCADE,
  position integer NOT NULL CHECK(position>0), title varchar(200) NOT NULL, description text, UNIQUE(course_version_id,position), UNIQUE(id,course_version_id)
);
CREATE TABLE course_lesson (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), module_id uuid NOT NULL REFERENCES course_module(id) ON DELETE CASCADE,
  position integer NOT NULL CHECK(position>0), title varchar(200) NOT NULL, body text, required_for_completion boolean NOT NULL DEFAULT true,
  UNIQUE(module_id,position), UNIQUE(id,module_id)
);
CREATE TABLE course_lesson_resource (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), lesson_id uuid NOT NULL REFERENCES course_lesson(id) ON DELETE CASCADE,
  library_resource_id uuid REFERENCES library_resource(id) ON DELETE RESTRICT, position integer NOT NULL CHECK(position>0), required_for_completion boolean NOT NULL DEFAULT true,
  resource_label varchar(200), UNIQUE(lesson_id,position), CHECK(library_resource_id IS NOT NULL OR resource_label IS NOT NULL)
);
CREATE TABLE lesson_quiz (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), lesson_id uuid NOT NULL UNIQUE REFERENCES course_lesson(id) ON DELETE CASCADE,
  title varchar(200) NOT NULL, pass_percent numeric(5,2) NOT NULL DEFAULT 70 CHECK(pass_percent BETWEEN 0 AND 100), max_attempts integer CHECK(max_attempts IS NULL OR max_attempts>0)
);
CREATE TABLE lesson_quiz_question (
  lesson_quiz_id uuid NOT NULL REFERENCES lesson_quiz(id) ON DELETE CASCADE, question_version_id uuid NOT NULL,
  position integer NOT NULL CHECK(position>0), points numeric(8,2) NOT NULL DEFAULT 1 CHECK(points>0), PRIMARY KEY(lesson_quiz_id,question_version_id), UNIQUE(lesson_quiz_id,position)
);
CREATE TABLE assignment (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), lesson_id uuid REFERENCES course_lesson(id) ON DELETE CASCADE,
  course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE CASCADE, title varchar(200) NOT NULL, instructions text NOT NULL,
  due_after_days integer CHECK(due_after_days IS NULL OR due_after_days>0), max_submissions integer NOT NULL DEFAULT 3 CHECK(max_submissions>0),
  pass_percent numeric(5,2) NOT NULL DEFAULT 60 CHECK(pass_percent BETWEEN 0 AND 100), allow_resubmission boolean NOT NULL DEFAULT true,
  UNIQUE(id,course_version_id), CHECK(lesson_id IS NOT NULL OR title<>'')
);
CREATE TABLE assignment_rubric_criterion (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), assignment_id uuid NOT NULL REFERENCES assignment(id) ON DELETE CASCADE,
  position integer NOT NULL CHECK(position>0), criterion varchar(500) NOT NULL, max_points numeric(8,2) NOT NULL CHECK(max_points>0), UNIQUE(assignment_id,position)
);
CREATE TABLE enrollment (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  course_id uuid NOT NULL REFERENCES course(id) ON DELETE RESTRICT, course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE RESTRICT,
  status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','COMPLETED','EXPIRED','CANCELLED','SUSPENDED')),
  enrolled_at timestamptz NOT NULL DEFAULT now(), learning_deadline_at timestamptz, certification_deadline_at timestamptz,
  completed_at timestamptz, closed_at timestamptz, close_reason varchar(32), UNIQUE(learner_id,course_id), UNIQUE(id,course_version_id),
  CHECK(learning_deadline_at IS NULL OR learning_deadline_at>enrolled_at), CHECK(certification_deadline_at IS NULL OR certification_deadline_at>enrolled_at)
);
CREATE TABLE assignment_submission (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), assignment_id uuid NOT NULL REFERENCES assignment(id) ON DELETE RESTRICT,
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT, attempt_no integer NOT NULL CHECK(attempt_no>0),
  context varchar(16) NOT NULL DEFAULT 'LESSON' CHECK(context IN ('LESSON','FINAL_ASSESSMENT')),
  status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','SUBMITTED','GRADED','RETURNED','WITHDRAWN')),
  answer_text text, submitted_at timestamptz, graded_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  score_percent numeric(5,2) CHECK(score_percent BETWEEN 0 AND 100), passed boolean, feedback text, graded_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(assignment_id,enrollment_id,context,attempt_no), UNIQUE(id,enrollment_id)
);
CREATE TABLE assignment_submission_media (
  submission_id uuid NOT NULL REFERENCES assignment_submission(id) ON DELETE CASCADE, media_asset_id uuid NOT NULL REFERENCES media_asset(id) ON DELETE RESTRICT,
  position integer NOT NULL CHECK(position>0), PRIMARY KEY(submission_id,media_asset_id), UNIQUE(submission_id,position)
);
CREATE TABLE submission_criterion_grade (
  submission_id uuid NOT NULL REFERENCES assignment_submission(id) ON DELETE CASCADE,
  criterion_id uuid NOT NULL REFERENCES assignment_rubric_criterion(id) ON DELETE RESTRICT, score numeric(8,2) NOT NULL CHECK(score>=0), feedback text,
  PRIMARY KEY(submission_id,criterion_id)
);
CREATE TABLE assessment (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE CASCADE,
  title varchar(200) NOT NULL, pass_percent numeric(5,2) NOT NULL DEFAULT 70 CHECK(pass_percent BETWEEN 0 AND 100),
  max_attempts integer CHECK(max_attempts IS NULL OR max_attempts>0), status varchar(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PUBLISHED','ARCHIVED')),
  requires_lesson_percent numeric(5,2) NOT NULL DEFAULT 100 CHECK(requires_lesson_percent BETWEEN 0 AND 100),
  UNIQUE(id,course_version_id)
);
CREATE TABLE assessment_question (
  assessment_id uuid NOT NULL REFERENCES assessment(id) ON DELETE CASCADE, question_version_id uuid NOT NULL,
  position integer NOT NULL CHECK(position>0), points numeric(8,2) NOT NULL DEFAULT 1 CHECK(points>0), PRIMARY KEY(assessment_id,question_version_id), UNIQUE(assessment_id,position)
);
CREATE TABLE assessment_assignment (
  assessment_id uuid NOT NULL REFERENCES assessment(id) ON DELETE CASCADE, assignment_id uuid NOT NULL REFERENCES assignment(id) ON DELETE RESTRICT,
  position integer NOT NULL CHECK(position>0), PRIMARY KEY(assessment_id,assignment_id), UNIQUE(assessment_id,position)
);
CREATE TABLE assessment_attempt (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), assessment_id uuid NOT NULL REFERENCES assessment(id) ON DELETE RESTRICT,
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT, attempt_no integer NOT NULL CHECK(attempt_no>0),
  status varchar(16) NOT NULL DEFAULT 'IN_PROGRESS' CHECK(status IN ('IN_PROGRESS','SUBMITTED','GRADED','PASSED','FAILED','EXPIRED')),
  score_percent numeric(5,2) CHECK(score_percent BETWEEN 0 AND 100), started_at timestamptz NOT NULL DEFAULT now(), submitted_at timestamptz, completed_at timestamptz,
  UNIQUE(assessment_id,enrollment_id,attempt_no), UNIQUE(id,enrollment_id)
);
CREATE TABLE assessment_attempt_submission (
  assessment_attempt_id uuid NOT NULL REFERENCES assessment_attempt(id) ON DELETE CASCADE, assignment_id uuid NOT NULL REFERENCES assignment(id) ON DELETE RESTRICT,
  assignment_submission_id uuid NOT NULL UNIQUE REFERENCES assignment_submission(id) ON DELETE RESTRICT, PRIMARY KEY(assessment_attempt_id,assignment_id)
);
CREATE TABLE assessment_attempt_question (
  attempt_id uuid NOT NULL REFERENCES assessment_attempt(id) ON DELETE CASCADE, question_version_id uuid NOT NULL,
  answer_snapshot jsonb NOT NULL DEFAULT '{}', is_correct boolean, points_awarded numeric(8,2), PRIMARY KEY(attempt_id,question_version_id)
);
ALTER TABLE organization_course_permission ADD CONSTRAINT fk_org_course_permission_org_course FOREIGN KEY(course_id,organization_id) REFERENCES course(id,organization_id) ON DELETE CASCADE;
CREATE INDEX ix_enrollment_learner_status ON enrollment(learner_id,status);
CREATE INDEX ix_enrollment_deadlines ON enrollment(status,learning_deadline_at,certification_deadline_at);

ALTER TABLE library_resource ADD CONSTRAINT ck_library_course_link CHECK ((resource_type='COURSE')=(course_version_id IS NOT NULL));

ALTER TABLE library_resource ADD CONSTRAINT fk_library_course_version FOREIGN KEY(course_version_id) REFERENCES course_version(id) ON DELETE CASCADE;

CREATE TABLE lesson_quiz_attempt (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), lesson_quiz_id uuid NOT NULL REFERENCES lesson_quiz(id) ON DELETE RESTRICT,
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT, attempt_no integer NOT NULL CHECK(attempt_no>0),
  status varchar(16) NOT NULL DEFAULT 'IN_PROGRESS' CHECK(status IN ('IN_PROGRESS','SUBMITTED','PASSED','FAILED','EXPIRED')),
  score_percent numeric(5,2) CHECK(score_percent BETWEEN 0 AND 100), started_at timestamptz NOT NULL DEFAULT now(), submitted_at timestamptz,
  UNIQUE(lesson_quiz_id,enrollment_id,attempt_no)
);
CREATE TABLE lesson_quiz_attempt_answer (
  attempt_id uuid NOT NULL REFERENCES lesson_quiz_attempt(id) ON DELETE CASCADE, question_version_id uuid NOT NULL,
  answer_snapshot jsonb NOT NULL DEFAULT '{}', is_correct boolean, points_awarded numeric(8,2), PRIMARY KEY(attempt_id,question_version_id)
);

CREATE TABLE lesson_progress (
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE CASCADE, lesson_id uuid NOT NULL REFERENCES course_lesson(id) ON DELETE RESTRICT,
  status varchar(16) NOT NULL DEFAULT 'NOT_STARTED' CHECK(status IN ('NOT_STARTED','IN_PROGRESS','COMPLETED')),
  started_at timestamptz, completed_at timestamptz, PRIMARY KEY(enrollment_id,lesson_id)
);

CREATE TABLE completion_evaluation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE RESTRICT,
  status varchar(20) NOT NULL CHECK(status IN ('COMPLETED','NOT_COMPLETED')), evaluated_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  evidence_snapshot jsonb NOT NULL, evaluated_at timestamptz NOT NULL DEFAULT now(), UNIQUE(enrollment_id)
);
