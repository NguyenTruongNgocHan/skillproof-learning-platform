-- Multiple historical enrollments are allowed; only one active/suspended enrollment
-- per learner and course may exist at a time.
ALTER TABLE enrollment DROP CONSTRAINT IF EXISTS enrollment_learner_id_course_id_key;
CREATE UNIQUE INDEX uq_enrollment_one_open_per_course
  ON enrollment(learner_id, course_id) WHERE status IN ('ACTIVE', 'SUSPENDED');

-- Course-version taxonomy is the content signal used by discovery/recommendation.
CREATE TABLE course_version_skill (
  course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE CASCADE,
  skill_id uuid NOT NULL REFERENCES skill(id) ON DELETE RESTRICT,
  weight numeric(5,2) NOT NULL DEFAULT 1 CHECK (weight > 0),
  PRIMARY KEY (course_version_id, skill_id)
);
CREATE INDEX ix_course_version_skill_skill ON course_version_skill(skill_id, course_version_id);

-- Recommendation output is an immutable, version-pinned snapshot. A Learning Path
-- is presented as an ordered list of these course recommendations, not a second
-- course/enrollment aggregate. Library practice resources may also appear in a run.
ALTER TABLE recommendation_item ADD COLUMN course_version_id uuid;
ALTER TABLE recommendation_item
  ADD CONSTRAINT ck_recommendation_course_version_pair
  CHECK ((course_id IS NULL) = (course_version_id IS NULL));
ALTER TABLE recommendation_item
  ADD CONSTRAINT fk_recommendation_course_version
  FOREIGN KEY (course_version_id, course_id)
  REFERENCES course_version(id, course_id) ON DELETE CASCADE;
CREATE INDEX ix_recommendation_run_course_version
  ON recommendation_item(run_id, course_version_id) WHERE course_version_id IS NOT NULL;

-- Preserve each grading decision and regrade request instead of overwriting the
-- submission's latest grade without an audit trail.
CREATE TABLE assignment_grade_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  submission_id uuid NOT NULL REFERENCES assignment_submission(id) ON DELETE RESTRICT,
  revision_no integer NOT NULL CHECK (revision_no > 0),
  grader_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  score_percent numeric(5,2) NOT NULL CHECK (score_percent BETWEEN 0 AND 100),
  passed boolean NOT NULL,
  feedback text,
  rubric_snapshot jsonb NOT NULL DEFAULT '[]'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (submission_id, revision_no)
);
CREATE INDEX ix_assignment_grade_event_history ON assignment_grade_event(submission_id, revision_no DESC);

CREATE TABLE assignment_regrade_request (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  submission_id uuid NOT NULL REFERENCES assignment_submission(id) ON DELETE RESTRICT,
  requested_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  reason text NOT NULL CHECK (length(btrim(reason)) BETWEEN 5 AND 4000),
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
  reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  review_reason text,
  requested_at timestamptz NOT NULL DEFAULT now(),
  reviewed_at timestamptz,
  CHECK ((status = 'PENDING' AND reviewed_at IS NULL) OR status <> 'PENDING')
);
CREATE UNIQUE INDEX uq_assignment_regrade_pending
  ON assignment_regrade_request(submission_id) WHERE status = 'PENDING';
CREATE INDEX ix_assignment_regrade_queue ON assignment_regrade_request(status, requested_at);

-- An assessment is a final course-version outcome. It must be either a quiz or a
-- written assignment, and only one published final assessment exists per version.
CREATE UNIQUE INDEX uq_assessment_one_published_per_version
  ON assessment(course_version_id) WHERE status = 'PUBLISHED';

CREATE FUNCTION guard_assessment_single_mode() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  assessment_key uuid;
  assessment_keys uuid[] := ARRAY[]::uuid[];
  has_questions boolean;
  has_assignments boolean;
  assessment_status varchar(16);
BEGIN
  IF TG_TABLE_NAME = 'assessment' THEN
    IF TG_OP = 'DELETE' THEN
      assessment_keys := array_append(assessment_keys, OLD.id);
    ELSE
      assessment_keys := array_append(assessment_keys, NEW.id);
    END IF;
  ELSE
    IF TG_OP <> 'DELETE' THEN
      assessment_keys := array_append(assessment_keys, NEW.assessment_id);
    END IF;
    IF TG_OP <> 'INSERT' THEN
      assessment_keys := array_append(assessment_keys, OLD.assessment_id);
    END IF;
  END IF;

  FOREACH assessment_key IN ARRAY assessment_keys LOOP
    IF assessment_key IS NULL THEN
      CONTINUE;
    END IF;

    SELECT status INTO assessment_status
      FROM assessment
      WHERE id = assessment_key;
    IF NOT FOUND THEN
      CONTINUE;
    END IF;

    SELECT EXISTS (
             SELECT 1 FROM assessment_question
             WHERE assessment_id = assessment_key
           ),
           EXISTS (
             SELECT 1 FROM assessment_assignment
             WHERE assessment_id = assessment_key
           )
      INTO has_questions, has_assignments;

    IF has_questions AND has_assignments THEN
      RAISE EXCEPTION 'An assessment must be either quiz-based or written-assignment-based';
    END IF;
    IF assessment_status = 'PUBLISHED'
       AND NOT (has_questions OR has_assignments) THEN
      RAISE EXCEPTION 'A published assessment must contain questions or a written assignment';
    END IF;
  END LOOP;

  RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER ct_assessment_mode_question
  AFTER INSERT OR UPDATE OR DELETE ON assessment_question DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION guard_assessment_single_mode();
CREATE CONSTRAINT TRIGGER ct_assessment_mode_assignment
  AFTER INSERT OR UPDATE OR DELETE ON assessment_assignment DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION guard_assessment_single_mode();
CREATE CONSTRAINT TRIGGER ct_assessment_mode_publish
  AFTER INSERT OR UPDATE OF status ON assessment DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION guard_assessment_single_mode();
