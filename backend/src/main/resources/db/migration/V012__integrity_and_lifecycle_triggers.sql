CREATE FUNCTION set_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN NEW.updated_at := now(); RETURN NEW; END $$;
CREATE TRIGGER trg_user_account_updated BEFORE UPDATE ON user_account FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_organization_updated BEFORE UPDATE ON organization FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_course_updated BEFORE UPDATE ON course FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_library_resource_updated BEFORE UPDATE ON library_resource FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_community_content_updated BEFORE UPDATE ON community_content FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE FUNCTION guard_user_account_lifecycle() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF TG_OP='INSERT' THEN
    IF NEW.status='PENDING_VERIFICATION' AND NEW.email_verified_at IS NOT NULL THEN RAISE EXCEPTION 'Pending account cannot be verified'; END IF;
    IF NEW.status='ACTIVE' AND NEW.email_verified_at IS NULL THEN RAISE EXCEPTION 'Active account must have verified email'; END IF;
    NEW.created_at:=now(); NEW.updated_at:=NEW.created_at;
  ELSE
    NEW.created_at:=OLD.created_at; NEW.updated_at:=now();
    IF OLD.email_verified_at IS NOT NULL AND NEW.email_verified_at IS DISTINCT FROM OLD.email_verified_at THEN RAISE EXCEPTION 'Email verification timestamp is immutable'; END IF;
    IF OLD.status='PENDING_VERIFICATION' AND NEW.status='ACTIVE' THEN NEW.email_verified_at:=now(); END IF;
    IF NEW.status='ACTIVE' AND NEW.email_verified_at IS NULL THEN RAISE EXCEPTION 'Active account must have verified email'; END IF;
  END IF; RETURN NEW; END $$;
DROP TRIGGER trg_user_account_updated ON user_account;
CREATE TRIGGER trg_user_account_lifecycle BEFORE INSERT OR UPDATE ON user_account FOR EACH ROW EXECUTE FUNCTION guard_user_account_lifecycle();

CREATE FUNCTION guard_course_certificate_organization() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE org_id uuid; BEGIN
  SELECT organization_id INTO org_id FROM course WHERE id=NEW.course_id;
  IF NEW.certificate_enabled AND org_id IS NULL THEN RAISE EXCEPTION 'Independent courses cannot issue certificates'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_course_version_certificate_owner BEFORE INSERT OR UPDATE OF course_id,certificate_enabled ON course_version FOR EACH ROW EXECUTE FUNCTION guard_course_certificate_organization();

CREATE FUNCTION guard_assessment_assignment_version() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE av uuid; ev uuid; BEGIN
  SELECT course_version_id INTO av FROM assignment WHERE id=NEW.assignment_id;
  SELECT course_version_id INTO ev FROM assessment WHERE id=NEW.assessment_id;
  IF av IS DISTINCT FROM ev THEN RAISE EXCEPTION 'Assessment assignment must belong to the same course version'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_assessment_assignment_version BEFORE INSERT OR UPDATE ON assessment_assignment FOR EACH ROW EXECUTE FUNCTION guard_assessment_assignment_version();

CREATE FUNCTION guard_enrollment_course_version() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE cv_course uuid; BEGIN
  SELECT course_id INTO cv_course FROM course_version WHERE id=NEW.course_version_id;
  IF cv_course IS DISTINCT FROM NEW.course_id THEN RAISE EXCEPTION 'Enrollment course and version mismatch'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_enrollment_version BEFORE INSERT OR UPDATE OF course_id,course_version_id ON enrollment FOR EACH ROW EXECUTE FUNCTION guard_enrollment_course_version();

CREATE FUNCTION guard_certificate_program_owner() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE course_org uuid; course_author uuid; cert_enabled boolean; issuer_org uuid; issuer_status varchar(16); BEGIN
  SELECT c.organization_id,c.created_by_user_id,v.certificate_enabled INTO course_org,course_author,cert_enabled FROM course_version v JOIN course c ON c.id=v.course_id WHERE v.id=NEW.course_version_id;
  SELECT organization_id,status INTO issuer_org,issuer_status FROM issuer_application WHERE id=NEW.issuer_application_id;
  IF course_org IS NULL OR course_org IS DISTINCT FROM NEW.organization_id OR issuer_org IS DISTINCT FROM NEW.organization_id OR course_author IS DISTINCT FROM NEW.author_user_id OR NOT cert_enabled OR issuer_status<>'APPROVED' THEN RAISE EXCEPTION 'Certificate program must match course author, approved issuer and certificate-enabled organization course'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_certification_program_owner BEFORE INSERT OR UPDATE ON certification_program FOR EACH ROW EXECUTE FUNCTION guard_certificate_program_owner();

CREATE FUNCTION guard_submission_assignment_version() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE av uuid; ev uuid; BEGIN
  SELECT course_version_id INTO av FROM assignment WHERE id=NEW.assignment_id;
  SELECT course_version_id INTO ev FROM enrollment WHERE id=NEW.enrollment_id;
  IF av IS DISTINCT FROM ev THEN RAISE EXCEPTION 'Assignment submission must match enrolled course version'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_submission_version BEFORE INSERT OR UPDATE OF assignment_id,enrollment_id ON assignment_submission FOR EACH ROW EXECUTE FUNCTION guard_submission_assignment_version();

CREATE FUNCTION guard_assessment_attempt_version() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE av uuid; ev uuid; BEGIN
  SELECT course_version_id INTO av FROM assessment WHERE id=NEW.assessment_id;
  SELECT course_version_id INTO ev FROM enrollment WHERE id=NEW.enrollment_id;
  IF av IS DISTINCT FROM ev THEN RAISE EXCEPTION 'Assessment attempt must match enrolled course version'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_assessment_attempt_version BEFORE INSERT OR UPDATE OF assessment_id,enrollment_id ON assessment_attempt FOR EACH ROW EXECUTE FUNCTION guard_assessment_attempt_version();

CREATE FUNCTION prevent_published_question_mutation() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE qid uuid; qstatus varchar(16); BEGIN
  qid:=COALESCE(NEW.question_id,OLD.question_id); SELECT status INTO qstatus FROM question WHERE id=qid;
  IF qstatus='APPROVED' AND TG_OP<>'INSERT' THEN RAISE EXCEPTION 'Approved question versions are immutable'; END IF;
  RETURN COALESCE(NEW,OLD); END $$;
CREATE TRIGGER trg_question_version_immutable BEFORE UPDATE OR DELETE ON question_version FOR EACH ROW EXECUTE FUNCTION prevent_published_question_mutation();

CREATE FUNCTION immutable_certificate_provenance() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Certificate provenance is immutable'; END $$;
CREATE TRIGGER trg_certificate_provenance_immutable BEFORE UPDATE OR DELETE ON certificate_provenance FOR EACH ROW EXECUTE FUNCTION immutable_certificate_provenance();

CREATE FUNCTION populate_enrollment_deadlines() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE learning_days integer; cert_days integer; BEGIN
  NEW.enrolled_at:=COALESCE(NEW.enrolled_at,now());
  SELECT learning_duration_days,certification_deadline_days INTO learning_days,cert_days FROM course_version WHERE id=NEW.course_version_id;
  IF NEW.learning_deadline_at IS NULL AND learning_days IS NOT NULL THEN NEW.learning_deadline_at:=NEW.enrolled_at + make_interval(days=>learning_days); END IF;
  IF NEW.certification_deadline_at IS NULL AND cert_days IS NOT NULL THEN NEW.certification_deadline_at:=NEW.enrolled_at + make_interval(days=>cert_days); END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_enrollment_deadline_snapshot BEFORE INSERT ON enrollment FOR EACH ROW EXECUTE FUNCTION populate_enrollment_deadlines();

CREATE FUNCTION guard_assessment_attempt_window() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE e enrollment%ROWTYPE; required_percent numeric; total_lessons integer; done_lessons integer; BEGIN
  SELECT * INTO e FROM enrollment WHERE id=NEW.enrollment_id FOR UPDATE;
  IF e.status NOT IN ('ACTIVE','COMPLETED') THEN RAISE EXCEPTION 'Enrollment is not eligible for assessment'; END IF;
  IF e.learning_deadline_at IS NOT NULL AND now()>e.learning_deadline_at THEN RAISE EXCEPTION 'Learning deadline passed'; END IF;
  IF e.certification_deadline_at IS NOT NULL AND now()>e.certification_deadline_at THEN RAISE EXCEPTION 'Certification deadline passed'; END IF;
  SELECT requires_lesson_percent INTO required_percent FROM assessment WHERE id=NEW.assessment_id;
  SELECT count(*) INTO total_lessons FROM course_lesson l JOIN course_module m ON m.id=l.module_id WHERE m.course_version_id=e.course_version_id AND l.required_for_completion;
  SELECT count(*) INTO done_lessons FROM lesson_progress lp JOIN course_lesson l ON l.id=lp.lesson_id JOIN course_module m ON m.id=l.module_id WHERE lp.enrollment_id=e.id AND lp.status='COMPLETED' AND l.required_for_completion;
  IF total_lessons>0 AND done_lessons::numeric*100/total_lessons<required_percent THEN RAISE EXCEPTION 'Required lesson progress not reached'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_assessment_attempt_window BEFORE INSERT ON assessment_attempt FOR EACH ROW EXECUTE FUNCTION guard_assessment_attempt_window();

CREATE FUNCTION guard_lesson_has_content() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE lid uuid; has_content boolean; BEGIN
  lid:=COALESCE(NEW.lesson_id,OLD.lesson_id);
  IF NOT EXISTS(SELECT 1 FROM course_lesson WHERE id=lid) THEN RETURN NULL; END IF;
  SELECT EXISTS(SELECT 1 FROM course_lesson_resource WHERE lesson_id=lid)
      OR EXISTS(SELECT 1 FROM lesson_quiz WHERE lesson_id=lid)
      OR EXISTS(SELECT 1 FROM assignment WHERE lesson_id=lid) INTO has_content;
  IF NOT has_content THEN RAISE EXCEPTION 'A lesson must contain at least one resource, quiz, or assignment'; END IF;
  RETURN NULL; END $$;
CREATE CONSTRAINT TRIGGER ct_lesson_content_lesson AFTER INSERT ON course_lesson DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION guard_lesson_has_content();
CREATE CONSTRAINT TRIGGER ct_lesson_content_resource AFTER INSERT OR UPDATE OR DELETE ON course_lesson_resource DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION guard_lesson_has_content();
CREATE CONSTRAINT TRIGGER ct_lesson_content_quiz AFTER INSERT OR UPDATE OR DELETE ON lesson_quiz DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION guard_lesson_has_content();
CREATE CONSTRAINT TRIGGER ct_lesson_content_assignment AFTER INSERT OR UPDATE OR DELETE ON assignment DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION guard_lesson_has_content();

CREATE INDEX ix_course_version_status ON course_version(status,course_id);
CREATE INDEX ix_assignment_submission_queue ON assignment_submission(status,submitted_at);
CREATE INDEX ix_assessment_attempt_enrollment ON assessment_attempt(enrollment_id,started_at DESC);
CREATE INDEX ix_community_content_public ON community_content(status,visibility,published_at DESC);
CREATE INDEX ix_outbox_pending ON outbox_event(created_at) WHERE status='PENDING';

CREATE FUNCTION guard_question_option_immutable() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE qid uuid; qstatus varchar(16); BEGIN
  qid:=COALESCE(NEW.question_version_id,OLD.question_version_id); SELECT q.status INTO qstatus FROM question q JOIN question_version v ON v.question_id=q.id WHERE v.id=qid;
  IF qstatus='APPROVED' THEN RAISE EXCEPTION 'Options of approved question versions are immutable'; END IF; RETURN COALESCE(NEW,OLD); END $$;
CREATE TRIGGER trg_question_option_immutable BEFORE INSERT OR UPDATE OR DELETE ON question_option FOR EACH ROW EXECUTE FUNCTION guard_question_option_immutable();
CREATE FUNCTION guard_question_version_children() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE qstatus varchar(16); BEGIN
  SELECT q.status INTO qstatus FROM question q JOIN question_version v ON v.question_id=q.id WHERE v.id=COALESCE(NEW.question_version_id,OLD.question_version_id);
  IF qstatus='APPROVED' THEN RAISE EXCEPTION 'Children of approved question versions are immutable'; END IF; RETURN COALESCE(NEW,OLD); END $$;
CREATE TRIGGER trg_question_skill_immutable BEFORE INSERT OR UPDATE OR DELETE ON question_version_skill FOR EACH ROW EXECUTE FUNCTION guard_question_version_children();
CREATE TRIGGER trg_question_media_immutable BEFORE INSERT OR UPDATE OR DELETE ON question_version_media FOR EACH ROW EXECUTE FUNCTION guard_question_version_children();

CREATE FUNCTION guard_assessment_submission_context() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE av uuid; ev uuid; sctx varchar(16); BEGIN
  SELECT course_version_id INTO av FROM assignment WHERE id=NEW.assignment_id;
  SELECT v.course_version_id INTO ev FROM assessment_attempt aa JOIN assessment v ON v.id=aa.assessment_id WHERE aa.id=NEW.assessment_attempt_id;
  SELECT context INTO sctx FROM assignment_submission WHERE id=NEW.assignment_submission_id;
  IF av IS DISTINCT FROM ev OR sctx<>'FINAL_ASSESSMENT' THEN RAISE EXCEPTION 'Final assessment submission does not match assessment course version/context'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_assessment_submission_context BEFORE INSERT OR UPDATE ON assessment_attempt_submission FOR EACH ROW EXECUTE FUNCTION guard_assessment_submission_context();

CREATE FUNCTION guard_certificate_eligibility() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE e enrollment%ROWTYPE; p certification_program%ROWTYPE; BEGIN
  SELECT * INTO e FROM enrollment WHERE id=NEW.enrollment_id;
  SELECT * INTO p FROM certification_program WHERE id=NEW.certification_program_id;
  IF e.course_version_id IS DISTINCT FROM p.course_version_id THEN RAISE EXCEPTION 'Certificate program and enrollment course version differ'; END IF;
  IF NEW.status IN ('ELIGIBLE','ISSUED') AND (e.status<>'COMPLETED' OR (e.certification_deadline_at IS NOT NULL AND e.completed_at>e.certification_deadline_at) OR p.status<>'APPROVED') THEN RAISE EXCEPTION 'Learner is not eligible for this certificate'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_certificate_eligibility BEFORE INSERT OR UPDATE ON certificate_eligibility FOR EACH ROW EXECUTE FUNCTION guard_certificate_eligibility();

CREATE FUNCTION guard_lesson_progress_context() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE ev enrollment%ROWTYPE; lv uuid; BEGIN
  SELECT * INTO ev FROM enrollment WHERE id=NEW.enrollment_id FOR UPDATE;
  SELECT m.course_version_id INTO lv FROM course_lesson l JOIN course_module m ON m.id=l.module_id WHERE l.id=NEW.lesson_id;
  IF ev.course_version_id IS DISTINCT FROM lv THEN RAISE EXCEPTION 'Lesson progress must belong to the enrolled course version'; END IF;
  IF ev.status<>'ACTIVE' OR (ev.learning_deadline_at IS NOT NULL AND now()>ev.learning_deadline_at) THEN RAISE EXCEPTION 'Learning period is closed'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_lesson_progress_context BEFORE INSERT OR UPDATE ON lesson_progress FOR EACH ROW EXECUTE FUNCTION guard_lesson_progress_context();

CREATE FUNCTION guard_submission_window() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE ev enrollment%ROWTYPE; BEGIN
  SELECT * INTO ev FROM enrollment WHERE id=NEW.enrollment_id;
  IF ev.status<>'ACTIVE' OR (ev.learning_deadline_at IS NOT NULL AND now()>ev.learning_deadline_at) THEN RAISE EXCEPTION 'Learning period is closed'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_submission_window BEFORE INSERT OR UPDATE ON assignment_submission FOR EACH ROW EXECUTE FUNCTION guard_submission_window();

CREATE FUNCTION guard_assessment_question_context() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NOT EXISTS(SELECT 1 FROM assessment_attempt aa JOIN assessment_question aq ON aq.assessment_id=aa.assessment_id WHERE aa.id=NEW.attempt_id AND aq.question_version_id=NEW.question_version_id) THEN
    RAISE EXCEPTION 'Attempt question is not included in the assessment snapshot'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_assessment_question_context BEFORE INSERT OR UPDATE ON assessment_attempt_question FOR EACH ROW EXECUTE FUNCTION guard_assessment_question_context();

CREATE FUNCTION guard_lesson_quiz_question_context() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NOT EXISTS(SELECT 1 FROM lesson_quiz q JOIN course_lesson l ON l.id=q.lesson_id JOIN course_module m ON m.id=l.module_id JOIN question_version v ON v.id=NEW.question_version_id JOIN question p ON p.id=v.question_id WHERE q.id=NEW.lesson_quiz_id AND p.bank_id=(SELECT id FROM question_bank WHERE singleton_key)) THEN
    RAISE EXCEPTION 'Lesson quiz question must belong to the shared question pool'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_lesson_quiz_question_context BEFORE INSERT OR UPDATE ON lesson_quiz_question FOR EACH ROW EXECUTE FUNCTION guard_lesson_quiz_question_context();

CREATE FUNCTION guard_enrollment_completion_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NEW.status='COMPLETED' AND (NEW.completed_at IS NULL OR (NEW.learning_deadline_at IS NOT NULL AND NEW.completed_at>NEW.learning_deadline_at)) THEN
    RAISE EXCEPTION 'Completion must be recorded within the learning deadline'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_enrollment_completion_snapshot BEFORE UPDATE OF status,completed_at ON enrollment FOR EACH ROW EXECUTE FUNCTION guard_enrollment_completion_snapshot();

CREATE FUNCTION guard_course_author_membership() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NEW.organization_id IS NOT NULL AND NOT EXISTS(
    SELECT 1 FROM organization_membership m JOIN user_account u ON u.id=m.user_id
    WHERE m.organization_id=NEW.organization_id AND m.user_id=NEW.created_by_user_id AND m.status='ACTIVE' AND u.role='ORGANIZER' AND u.status='ACTIVE'
  ) THEN RAISE EXCEPTION 'Organization course author must be an active organizer member'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_course_author_membership BEFORE INSERT OR UPDATE OF organization_id,created_by_user_id ON course FOR EACH ROW EXECUTE FUNCTION guard_course_author_membership();

CREATE FUNCTION guard_assessment_submission_membership() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NOT EXISTS(SELECT 1 FROM assessment_attempt aa JOIN assessment_assignment ax ON ax.assessment_id=aa.assessment_id AND ax.assignment_id=NEW.assignment_id WHERE aa.id=NEW.assessment_attempt_id) THEN
    RAISE EXCEPTION 'Assignment is not part of this final assessment'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_assessment_submission_membership BEFORE INSERT OR UPDATE ON assessment_attempt_submission FOR EACH ROW EXECUTE FUNCTION guard_assessment_submission_membership();

CREATE FUNCTION guard_certificate_eligibility_attempt() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE ast varchar(16); ae uuid; BEGIN
  IF NEW.assessment_attempt_id IS NOT NULL THEN
    SELECT status,enrollment_id INTO ast,ae FROM assessment_attempt WHERE id=NEW.assessment_attempt_id;
    IF ae IS DISTINCT FROM NEW.enrollment_id OR ast<>'PASSED' THEN RAISE EXCEPTION 'Certificate requires a passed assessment attempt for the same enrollment'; END IF;
  END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_certificate_eligibility_attempt BEFORE INSERT OR UPDATE ON certificate_eligibility FOR EACH ROW EXECUTE FUNCTION guard_certificate_eligibility_attempt();

CREATE FUNCTION guard_battle_question_public_pool() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NOT EXISTS(SELECT 1 FROM question_version v JOIN question q ON q.id=v.question_id WHERE v.id=NEW.question_version_id AND v.status='APPROVED' AND q.status='APPROVED' AND q.visibility='PUBLIC') THEN
    RAISE EXCEPTION 'Battle question must be approved and public'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_battle_question_public_pool BEFORE INSERT OR UPDATE ON battle_question FOR EACH ROW EXECUTE FUNCTION guard_battle_question_public_pool();

CREATE FUNCTION guard_certificate_record() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE elig certificate_eligibility%ROWTYPE; BEGIN
  SELECT * INTO elig FROM certificate_eligibility WHERE certification_program_id=NEW.certification_program_id AND enrollment_id=NEW.enrollment_id;
  IF NOT FOUND OR elig.status NOT IN ('ELIGIBLE','ISSUED') THEN RAISE EXCEPTION 'Certificate requires eligible enrollment'; END IF;
  IF NOT EXISTS(SELECT 1 FROM enrollment e WHERE e.id=NEW.enrollment_id AND e.learner_id=NEW.learner_id) THEN RAISE EXCEPTION 'Certificate learner does not match enrollment'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_certificate_record BEFORE INSERT OR UPDATE ON certificate FOR EACH ROW EXECUTE FUNCTION guard_certificate_record();

CREATE FUNCTION guard_lesson_quiz_attempt_context() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE ev enrollment%ROWTYPE; qv uuid; BEGIN
  SELECT * INTO ev FROM enrollment WHERE id=NEW.enrollment_id FOR UPDATE;
  SELECT m.course_version_id INTO qv FROM lesson_quiz q JOIN course_lesson l ON l.id=q.lesson_id JOIN course_module m ON m.id=l.module_id WHERE q.id=NEW.lesson_quiz_id;
  IF ev.course_version_id IS DISTINCT FROM qv THEN RAISE EXCEPTION 'Lesson quiz does not belong to enrollment version'; END IF;
  IF ev.status<>'ACTIVE' OR (ev.learning_deadline_at IS NOT NULL AND now()>ev.learning_deadline_at) THEN RAISE EXCEPTION 'Learning period is closed'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_lesson_quiz_attempt_context BEFORE INSERT OR UPDATE ON lesson_quiz_attempt FOR EACH ROW EXECUTE FUNCTION guard_lesson_quiz_attempt_context();

CREATE FUNCTION guard_lesson_quiz_answer_context() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN
  IF NOT EXISTS(SELECT 1 FROM lesson_quiz_attempt a JOIN lesson_quiz_question q ON q.lesson_quiz_id=a.lesson_quiz_id AND q.question_version_id=NEW.question_version_id WHERE a.id=NEW.attempt_id) THEN RAISE EXCEPTION 'Question is not part of this lesson quiz'; END IF;
  RETURN NEW; END $$;
CREATE TRIGGER trg_lesson_quiz_answer_context BEFORE INSERT OR UPDATE ON lesson_quiz_attempt_answer FOR EACH ROW EXECUTE FUNCTION guard_lesson_quiz_answer_context();
