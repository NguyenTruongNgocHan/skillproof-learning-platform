-- Course access and course completion follow the learning deadline. The
-- certification deadline only controls certificate eligibility; it must not
-- prevent a learner from completing an otherwise-open course.
CREATE OR REPLACE FUNCTION guard_assessment_attempt_window() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE enrollment_row enrollment%ROWTYPE;
DECLARE required_percent numeric;
DECLARE total_lessons integer;
DECLARE completed_lessons integer;
BEGIN
  SELECT * INTO enrollment_row
    FROM enrollment WHERE id=NEW.enrollment_id FOR UPDATE;

  IF enrollment_row.status NOT IN ('ACTIVE','COMPLETED') THEN
    RAISE EXCEPTION 'Enrollment is not eligible for assessment';
  END IF;
  IF enrollment_row.learning_deadline_at IS NOT NULL
     AND now()>enrollment_row.learning_deadline_at THEN
    RAISE EXCEPTION 'Learning deadline passed';
  END IF;

  SELECT requires_lesson_percent INTO required_percent
    FROM assessment WHERE id=NEW.assessment_id;
  SELECT count(*) INTO total_lessons
    FROM course_lesson l JOIN course_module m ON m.id=l.module_id
    WHERE m.course_version_id=enrollment_row.course_version_id
      AND l.required_for_completion;
  SELECT count(*) INTO completed_lessons
    FROM lesson_progress lp
    JOIN course_lesson l ON l.id=lp.lesson_id
    JOIN course_module m ON m.id=l.module_id
    WHERE lp.enrollment_id=enrollment_row.id
      AND lp.status='COMPLETED' AND l.required_for_completion;

  IF total_lessons>0 AND completed_lessons::numeric*100/total_lessons<required_percent THEN
    RAISE EXCEPTION 'Required lesson progress not reached';
  END IF;
  RETURN NEW;
END $$;
