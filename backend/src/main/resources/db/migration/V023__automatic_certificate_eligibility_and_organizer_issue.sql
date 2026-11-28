-- Persist eligibility from completed learning and the published final
-- assessment. The assessment is optional; if present it must have a passed
-- attempt. Eligibility is separate from issuance and certificate validity.
CREATE OR REPLACE FUNCTION refresh_certificate_eligibility_for_enrollment(p_enrollment_id uuid)
RETURNS void LANGUAGE plpgsql AS $$
DECLARE ev record;
DECLARE chosen_attempt uuid;
DECLARE eligible boolean;
DECLARE explanation text;
BEGIN
  SELECT e.id,e.course_version_id,e.status,e.completed_at,e.certification_deadline_at,
         ce.status completion_status,ce.evaluated_at
    INTO ev
    FROM enrollment e
    LEFT JOIN completion_evaluation ce ON ce.enrollment_id=e.id
    WHERE e.id=p_enrollment_id;
  IF NOT FOUND THEN RETURN; END IF;

  SELECT aa.id INTO chosen_attempt
    FROM assessment a
    JOIN assessment_attempt aa ON aa.assessment_id=a.id
    WHERE a.course_version_id=ev.course_version_id AND a.status='PUBLISHED'
      AND aa.enrollment_id=ev.id AND aa.status='PASSED'
    ORDER BY aa.completed_at DESC NULLS LAST,aa.started_at DESC,aa.id
    LIMIT 1;

  eligible := ev.status='COMPLETED' AND ev.completion_status='COMPLETED'
    AND (ev.certification_deadline_at IS NULL OR ev.completed_at<=ev.certification_deadline_at)
    AND (NOT EXISTS(SELECT 1 FROM assessment a WHERE a.course_version_id=ev.course_version_id AND a.status='PUBLISHED')
         OR chosen_attempt IS NOT NULL);
  explanation := CASE
    WHEN ev.status<>'COMPLETED' OR ev.completion_status IS DISTINCT FROM 'COMPLETED' THEN 'Required course work is not complete'
    WHEN ev.certification_deadline_at IS NOT NULL AND ev.completed_at>ev.certification_deadline_at THEN 'Certification eligibility deadline was missed'
    WHEN EXISTS(SELECT 1 FROM assessment a WHERE a.course_version_id=ev.course_version_id AND a.status='PUBLISHED') AND chosen_attempt IS NULL THEN 'A passed final assessment is required'
    ELSE 'Required course work and final assessment passed'
  END;

  INSERT INTO certificate_eligibility(certification_program_id,enrollment_id,assessment_attempt_id,status,reason,evaluated_at)
    SELECT p.id,ev.id,chosen_attempt,CASE WHEN eligible THEN 'ELIGIBLE' ELSE 'INELIGIBLE' END,explanation,now()
      FROM certification_program p WHERE p.course_version_id=ev.course_version_id AND p.status='APPROVED'
    ON CONFLICT(certification_program_id,enrollment_id) DO UPDATE
      SET assessment_attempt_id=EXCLUDED.assessment_attempt_id,
          status=CASE WHEN certificate_eligibility.status='ISSUED' THEN 'ISSUED' ELSE EXCLUDED.status END,
          reason=CASE WHEN certificate_eligibility.status='ISSUED' THEN certificate_eligibility.reason ELSE EXCLUDED.reason END,
          evaluated_at=now();
END $$;

CREATE OR REPLACE FUNCTION trigger_refresh_certificate_eligibility() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE enrollment_key uuid;
DECLARE each_enrollment record;
BEGIN
  IF TG_TABLE_NAME='certification_program' THEN
    IF NEW.status='APPROVED' THEN
      FOR each_enrollment IN SELECT id FROM enrollment WHERE course_version_id=NEW.course_version_id LOOP
        PERFORM refresh_certificate_eligibility_for_enrollment(each_enrollment.id);
      END LOOP;
    END IF;
    RETURN NEW;
  ELSIF TG_TABLE_NAME='enrollment' THEN
    enrollment_key := NEW.id;
  ELSIF TG_TABLE_NAME='completion_evaluation' THEN
    enrollment_key := NEW.enrollment_id;
  ELSIF TG_TABLE_NAME='assessment_attempt' THEN
    enrollment_key := NEW.enrollment_id;
  END IF;
  PERFORM refresh_certificate_eligibility_for_enrollment(enrollment_key);
  RETURN NEW;
END $$;

CREATE TRIGGER trg_eligibility_after_completion
  AFTER INSERT OR UPDATE ON completion_evaluation
  FOR EACH ROW EXECUTE FUNCTION trigger_refresh_certificate_eligibility();
CREATE TRIGGER trg_eligibility_after_enrollment_completion
  AFTER UPDATE OF status,completed_at ON enrollment
  FOR EACH ROW EXECUTE FUNCTION trigger_refresh_certificate_eligibility();
CREATE TRIGGER trg_eligibility_after_assessment
  AFTER INSERT OR UPDATE OF status ON assessment_attempt
  FOR EACH ROW EXECUTE FUNCTION trigger_refresh_certificate_eligibility();
CREATE TRIGGER trg_eligibility_after_program_decision
  AFTER UPDATE OF status ON certification_program
  FOR EACH ROW EXECUTE FUNCTION trigger_refresh_certificate_eligibility();

-- Make existing eligible learners visible to organizer issuance screens.
DO $$
DECLARE enrollment_row record;
BEGIN
  FOR enrollment_row IN SELECT id FROM enrollment LOOP
    PERFORM refresh_certificate_eligibility_for_enrollment(enrollment_row.id);
  END LOOP;
END $$;

