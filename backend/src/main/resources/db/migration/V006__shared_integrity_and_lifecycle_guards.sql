-- ============================================================
-- Cross-feature integrity constraints
-- ============================================================
-- Fresh-database baseline only. See README.md.

CREATE FUNCTION skillproof_require_draft(version_id uuid) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS(SELECT 1 FROM course_version v WHERE v.id=version_id AND v.status='DRAFT') THEN
        RAISE EXCEPTION 'Course version must be draft' USING ERRCODE='23514';
    END IF;
END $$;

CREATE FUNCTION skillproof_guard_version_content() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target UUID;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        IF TG_TABLE_NAME='course_module' THEN target := OLD.version_id;
        ELSE SELECT version_id INTO target FROM course_module WHERE id=OLD.module_id; END IF;
        PERFORM skillproof_require_draft(target);
    END IF;
    IF TG_OP <> 'DELETE' THEN
        IF TG_TABLE_NAME='course_module' THEN target := NEW.version_id;
        ELSE SELECT version_id INTO target FROM course_module WHERE id=NEW.module_id; END IF;
        PERFORM skillproof_require_draft(target);
    END IF;
    RETURN COALESCE(NEW,OLD);
END $$;

CREATE FUNCTION skillproof_guard_used_question() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    qv UUID;
BEGIN
    qv := CASE
        WHEN TG_TABLE_NAME = 'question_option'
            THEN COALESCE(NEW.question_version_id, OLD.question_version_id)
        ELSE COALESCE(NEW.id, OLD.id)
    END;

    IF EXISTS (
        SELECT 1
        FROM assessment_question
        WHERE question_version_id = qv
    )
    OR EXISTS (
        SELECT 1
        FROM attempt_question
        WHERE question_version_id = qv
    ) THEN
        RAISE EXCEPTION 'Used question version is immutable' USING ERRCODE='23514';
    END IF;

    RETURN COALESCE(NEW, OLD);
END
$$;

CREATE FUNCTION skillproof_guard_progress_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM enrollment e
        JOIN course_module m
            ON m.version_id = e.version_id
        JOIN course_resource r
            ON r.module_id = m.id
        WHERE e.id = NEW.enrollment_id
          AND r.id = NEW.resource_id
    ) THEN
        RAISE EXCEPTION 'Resource is outside the enrolled version' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END
$$;

CREATE FUNCTION skillproof_guard_policy() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM course_version
        WHERE id = OLD.version_id
          AND status <> 'DRAFT'
    ) THEN
        RAISE EXCEPTION 'Published completion policy is immutable' USING ERRCODE='23514';
    END IF;

    RETURN COALESCE(NEW, OLD);
END
$$;

CREATE FUNCTION skillproof_guard_assessment() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'assessment' THEN
        IF OLD.status = 'PUBLISHED' THEN
            RAISE EXCEPTION 'Published assessment is immutable' USING ERRCODE='23514';
        END IF;
    ELSE
        IF EXISTS (
            SELECT 1
            FROM assessment
            WHERE id = COALESCE(
                NEW.assessment_id,
                OLD.assessment_id
            )
              AND status = 'PUBLISHED'
        ) THEN
            RAISE EXCEPTION
                'Published assessment questions are immutable' USING ERRCODE='23514';
        END IF;
    END IF;

    RETURN COALESCE(NEW, OLD);
END
$$;

CREATE FUNCTION skillproof_guard_assessment_context() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM course_version v
        JOIN course p
            ON p.id = v.course_id
        WHERE v.id = NEW.version_id
          AND p.organization_id IS NOT DISTINCT FROM NEW.organization_id
    ) THEN
        RAISE EXCEPTION
            'Assessment organization differs from course owner' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END
$$;

CREATE FUNCTION skillproof_guard_assessment_question_context() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM assessment a
        JOIN question_version v
            ON v.id = NEW.question_version_id
        JOIN question q
            ON q.id = v.question_id
        JOIN question_bank b
            ON b.id = q.bank_id
        WHERE a.id = NEW.assessment_id
          AND a.organization_id IS NOT DISTINCT FROM b.organization_id
          AND (a.organization_id IS NOT NULL OR b.created_by = (SELECT c.created_by FROM course c JOIN course_version cv ON cv.course_id=c.id WHERE cv.id=a.version_id))
    ) THEN
        RAISE EXCEPTION
            'Question belongs to another organization' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END
$$;

CREATE FUNCTION skillproof_guard_attempt_context() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM assessment a
        JOIN enrollment e
            ON e.version_id = a.version_id
        WHERE a.id = NEW.assessment_id
          AND e.id = NEW.enrollment_id
          AND e.learner_id = NEW.learner_id
    ) THEN
        RAISE EXCEPTION
            'Attempt does not match enrollment, learner or version' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END
$$;

CREATE FUNCTION skillproof_guard_attempt_question_context() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM assessment_attempt t
        JOIN assessment_question aq
            ON aq.assessment_id = t.assessment_id
        WHERE t.id = NEW.attempt_id
          AND aq.question_version_id = NEW.question_version_id
    ) THEN
        RAISE EXCEPTION
            'Attempt question is outside assessment snapshot' USING ERRCODE='23514';
    END IF;

    RETURN NEW;
END
$$;

CREATE FUNCTION skillproof_guard_version_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status <> 'DRAFT' AND (
        (to_jsonb(NEW)-'status') IS DISTINCT FROM (to_jsonb(OLD)-'status')
        OR NOT(OLD.status='PUBLISHED' AND NEW.status='ARCHIVED' OR NEW.status=OLD.status)) THEN
        RAISE EXCEPTION 'Published course version snapshot is immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_validate_activity_owner(target_version uuid, target_scope varchar, target_owner uuid) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    IF NOT ((target_scope='COURSE' AND target_owner=target_version)
        OR (target_scope='MODULE' AND EXISTS(SELECT 1 FROM course_module m WHERE m.id=target_owner AND m.version_id=target_version))
        OR (target_scope='LESSON' AND EXISTS(SELECT 1 FROM course_lesson l JOIN course_module m ON l.module_id=m.id WHERE l.id=target_owner AND m.version_id=target_version))) THEN
        RAISE EXCEPTION 'Activity owner must belong to its course version' USING ERRCODE='23514';
    END IF;
END $$;

CREATE FUNCTION skillproof_guard_activity_owner() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP <> 'DELETE' THEN
        PERFORM skillproof_require_draft(NEW.version_id);
        PERFORM skillproof_validate_activity_owner(NEW.version_id,NEW.owner_scope,NEW.owner_id);
    END IF;
    IF TG_OP <> 'INSERT' THEN PERFORM skillproof_require_draft(OLD.version_id); END IF;
    RETURN COALESCE(NEW,OLD);
END $$;

CREATE FUNCTION skillproof_guard_submission() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='INSERT' AND NOT EXISTS(SELECT 1 FROM assignment a JOIN enrollment e ON a.version_id=e.version_id
      WHERE a.id=NEW.assignment_id AND e.id=NEW.enrollment_id AND e.learner_id=NEW.learner_id) THEN RAISE EXCEPTION 'Submission enrollment mismatch' USING ERRCODE='23514'; END IF;
    IF TG_OP='UPDATE' AND (OLD.status='GRADED' OR OLD.assignment_id<>NEW.assignment_id OR OLD.enrollment_id<>NEW.enrollment_id OR OLD.learner_id<>NEW.learner_id) THEN
        RAISE EXCEPTION 'Final submission/context is immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_guard_lesson_progress() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS(SELECT 1 FROM enrollment e JOIN course_module m ON m.version_id=e.version_id JOIN course_lesson l ON l.module_id=m.id
       WHERE e.id=NEW.enrollment_id AND l.id=NEW.lesson_id) THEN RAISE EXCEPTION 'Lesson is outside enrollment' USING ERRCODE='23514'; END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_guard_product() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.product_type IN ('COURSE','CERTIFICATION') AND NOT EXISTS(SELECT 1 FROM course_version WHERE id=NEW.product_id))
       OR (NEW.product_type='RESOURCE' AND NOT EXISTS(SELECT 1 FROM library_resource WHERE id=NEW.product_id)) THEN
        RAISE EXCEPTION 'Product does not exist' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_guard_path_item() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS(SELECT 1 FROM course_version WHERE id=NEW.course_version_id AND status='DRAFT') THEN RAISE EXCEPTION 'Path requires published course' USING ERRCODE='23514'; END IF;
    IF NEW.prerequisite_item_id IS NOT NULL AND NOT EXISTS(SELECT 1 FROM learning_path_item WHERE id=NEW.prerequisite_item_id AND path_id=NEW.path_id AND position<NEW.position) THEN
        RAISE EXCEPTION 'Prerequisite must precede this path item' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_guard_library_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status IN ('PUBLISHED','WITHDRAWN') AND (to_jsonb(NEW)-'status') IS DISTINCT FROM (to_jsonb(OLD)-'status') THEN
       RAISE EXCEPTION 'Published library content is immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_guard_media_target() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target UUID;
BEGIN
    IF NEW.scope='RESOURCE' THEN
        SELECT m.version_id INTO target FROM course_resource r JOIN course_module m ON r.module_id=m.id WHERE r.id=NEW.resource_id;
        PERFORM skillproof_require_draft(target);
    ELSIF NEW.scope='LIBRARY' AND NOT EXISTS(SELECT 1 FROM library_resource WHERE id=NEW.library_resource_id AND status IN ('DRAFT','REJECTED')) THEN
        RAISE EXCEPTION 'Library attachments require draft' USING ERRCODE='23514';
    ELSIF NEW.scope='SUBMISSION' AND NOT EXISTS(SELECT 1 FROM assignment_submission WHERE id=NEW.submission_id AND status='DRAFT') THEN
        RAISE EXCEPTION 'Submission attachments require draft' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_immutable_certificate_provenance() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Certificate provenance is immutable' USING ERRCODE='23514'; END $$;

CREATE FUNCTION skillproof_guard_rubric() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE aid UUID; vid UUID;
BEGIN
 aid := CASE WHEN TG_OP='DELETE' THEN OLD.assignment_id ELSE NEW.assignment_id END;
 SELECT version_id INTO vid FROM assignment WHERE id=aid;
 -- Parent deletion is already guarded by the assignment draft trigger.
 IF vid IS NOT NULL THEN PERFORM skillproof_require_draft(vid); END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; END IF;
 RETURN NEW;
END $$;

CREATE FUNCTION skillproof_immutable_criterion_grade() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Criterion grade is final' USING ERRCODE='23514'; END $$;

CREATE FUNCTION skillproof_require_rubric_weights() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE aid UUID; total INTEGER;
BEGIN
 aid:=CASE WHEN TG_OP='DELETE' THEN OLD.assignment_id ELSE NEW.assignment_id END;
 SELECT coalesce(sum(weight),0) INTO total FROM assignment_rubric_criterion WHERE assignment_id=aid;
 IF total NOT IN (0,100) THEN RAISE EXCEPTION 'Rubric weights must total 100' USING ERRCODE='23514'; END IF;
 RETURN NULL;
END $$;

CREATE FUNCTION skillproof_guard_criterion_context() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM assignment_submission s
        JOIN assignment_rubric_criterion c ON c.assignment_id = s.assignment_id
        WHERE s.id = NEW.submission_id AND c.id = NEW.criterion_id AND s.status = 'GRADED'
    ) THEN
        RAISE EXCEPTION 'Criterion grade does not match a graded assignment submission'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION skillproof_require_complete_rubric_grade() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE sid UUID; aid UUID; expected INTEGER; actual INTEGER; weighted INTEGER; final_score INTEGER;
BEGIN
    IF TG_TABLE_NAME = 'assignment_submission' THEN
        sid := NEW.id;
    ELSE
        sid := NEW.submission_id;
    END IF;
    SELECT assignment_id, score_percent INTO aid, final_score
    FROM assignment_submission WHERE id = sid AND status = 'GRADED';
    IF aid IS NULL THEN RETURN NULL; END IF;
    SELECT count(*) INTO expected FROM assignment_rubric_criterion WHERE assignment_id = aid;
    IF expected = 0 THEN RETURN NULL; END IF;
    SELECT count(*), coalesce(sum(g.score * c.weight), 0) INTO actual, weighted
    FROM submission_criterion_grade g JOIN assignment_rubric_criterion c ON c.id = g.criterion_id
    WHERE g.submission_id = sid AND c.assignment_id = aid;
    IF actual <> expected OR final_score <> (weighted + 50) / 100 THEN
        RAISE EXCEPTION 'Final score must match a complete rubric grade' USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END $$;

CREATE FUNCTION skillproof_immutable_audit_evidence() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Audit and credential provenance are append-only' USING ERRCODE = '23514';
END $$;

CREATE FUNCTION skillproof_guard_certificate_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(NEW) - 'status' - 'revoked_at' - 'revocation_reason')
        IS DISTINCT FROM (to_jsonb(OLD) - 'status' - 'revoked_at' - 'revocation_reason')
        OR (OLD.status = 'REVOKED' AND to_jsonb(NEW) IS DISTINCT FROM to_jsonb(OLD))
        OR NEW.status NOT IN ('ISSUED', 'REVOKED') THEN
        RAISE EXCEPTION 'Certificate issuance snapshot is immutable; revocation is final'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER guard_module BEFORE INSERT OR DELETE OR UPDATE ON course_module FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_version_content();

CREATE TRIGGER guard_resource BEFORE INSERT OR DELETE OR UPDATE ON course_resource FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_version_content();

CREATE TRIGGER guard_question_version BEFORE DELETE OR UPDATE ON question_version FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_used_question();

CREATE TRIGGER guard_question_option BEFORE INSERT OR DELETE OR UPDATE ON question_option FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_used_question();

CREATE TRIGGER guard_progress_version BEFORE INSERT OR UPDATE ON resource_progress FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_progress_version();

CREATE TRIGGER guard_completion_policy BEFORE DELETE OR UPDATE ON completion_policy FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_policy();

CREATE TRIGGER guard_assessment BEFORE DELETE OR UPDATE ON assessment FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_assessment();

CREATE TRIGGER guard_assessment_questions BEFORE INSERT OR DELETE OR UPDATE ON assessment_question FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_assessment();

CREATE TRIGGER guard_assessment_context BEFORE INSERT OR UPDATE ON assessment FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_assessment_context();

CREATE TRIGGER guard_assessment_question_context BEFORE INSERT OR UPDATE ON assessment_question FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_assessment_question_context();

CREATE TRIGGER guard_attempt_context BEFORE INSERT ON assessment_attempt FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_attempt_context();

CREATE TRIGGER guard_attempt_question_context BEFORE INSERT ON attempt_question FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_attempt_question_context();

CREATE TRIGGER guard_lesson BEFORE INSERT OR DELETE OR UPDATE ON course_lesson FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_version_content();

CREATE TRIGGER guard_version_snapshot BEFORE UPDATE ON course_version FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_version_snapshot();

CREATE TRIGGER guard_assignment_owner BEFORE INSERT OR DELETE OR UPDATE ON assignment FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_activity_owner();

CREATE TRIGGER guard_assessment_owner BEFORE INSERT OR DELETE OR UPDATE ON assessment FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_activity_owner();

CREATE TRIGGER guard_submission BEFORE INSERT OR UPDATE ON assignment_submission FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_submission();

CREATE TRIGGER guard_lesson_progress BEFORE INSERT OR UPDATE ON lesson_progress FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_lesson_progress();

CREATE TRIGGER guard_access_product BEFORE INSERT OR UPDATE ON access_grant FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_product();

CREATE TRIGGER guard_payment_product BEFORE INSERT OR UPDATE ON payment_order FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_product();

CREATE TRIGGER guard_path_item BEFORE INSERT OR UPDATE ON learning_path_item FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_path_item();

CREATE TRIGGER guard_library_snapshot BEFORE UPDATE ON library_resource FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_library_snapshot();

CREATE TRIGGER guard_media_target BEFORE INSERT ON media_asset FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_media_target();

CREATE TRIGGER certificate_provenance_immutable BEFORE DELETE OR UPDATE ON certificate_provenance FOR EACH ROW EXECUTE PROCEDURE skillproof_immutable_certificate_provenance();

CREATE TRIGGER assignment_rubric_draft BEFORE INSERT OR DELETE OR UPDATE ON assignment_rubric_criterion FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_rubric();

CREATE TRIGGER criterion_grade_final BEFORE DELETE OR UPDATE ON submission_criterion_grade FOR EACH ROW EXECUTE PROCEDURE skillproof_immutable_criterion_grade();

CREATE CONSTRAINT TRIGGER rubric_weight_total AFTER INSERT OR DELETE OR UPDATE ON assignment_rubric_criterion DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE PROCEDURE skillproof_require_rubric_weights();

CREATE TRIGGER criterion_grade_context BEFORE INSERT ON submission_criterion_grade FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_criterion_context();

CREATE CONSTRAINT TRIGGER rubric_submission_complete AFTER INSERT OR UPDATE ON assignment_submission DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE PROCEDURE skillproof_require_complete_rubric_grade();

CREATE CONSTRAINT TRIGGER rubric_lines_complete AFTER INSERT ON submission_criterion_grade DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE PROCEDURE skillproof_require_complete_rubric_grade();

CREATE TRIGGER audit_entry_final BEFORE DELETE OR UPDATE ON audit_entry FOR EACH ROW EXECUTE PROCEDURE skillproof_immutable_audit_evidence();

CREATE TRIGGER credential_provenance_final BEFORE DELETE OR UPDATE ON certificate_provenance FOR EACH ROW EXECUTE PROCEDURE skillproof_immutable_audit_evidence();

CREATE TRIGGER review_moderation_final BEFORE DELETE OR UPDATE ON review_moderation_entry FOR EACH ROW EXECUTE PROCEDURE skillproof_immutable_audit_evidence();

CREATE TRIGGER certificate_snapshot_final BEFORE UPDATE ON certificate FOR EACH ROW EXECUTE PROCEDURE skillproof_guard_certificate_snapshot();


-- ============================================================
-- Evidence snapshots and immutable settlement rules
-- ============================================================
-- Additive freeze migration. Never change V1--V7 on an existing Flyway database.
ALTER TABLE course ADD COLUMN suspended boolean NOT NULL DEFAULT false;
ALTER TABLE course ADD COLUMN moderation_reason varchar(1000);
ALTER TABLE question_bank ADD COLUMN archived boolean NOT NULL DEFAULT false;
ALTER TABLE question ADD COLUMN archived boolean NOT NULL DEFAULT false;

CREATE TABLE organization_revision_evidence (
    id uuid PRIMARY KEY,
    revision_id uuid NOT NULL REFERENCES organization_application_revision(id),
    evidence_id uuid NOT NULL REFERENCES organization_evidence(id),
    media_id uuid NOT NULL REFERENCES media_asset(id),
    kind varchar(40) NOT NULL,
    title varchar(180) NOT NULL,
    expires_at timestamptz,
    sha256 varchar(64) NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'UPLOADED' CHECK(status IN ('UPLOADED','ACCEPTED','REJECTED','NEEDS_INFORMATION')),
    reason varchar(1000),
    reviewer_id uuid REFERENCES user_account(id),
    reviewed_at timestamptz,
    UNIQUE(revision_id,evidence_id)
);

-- Existing classifications have no edit API. Capture their current immutable metadata for existing submissions.
INSERT INTO organization_revision_evidence(id,revision_id,evidence_id,media_id,kind,title,expires_at,sha256,status,reason,reviewer_id,reviewed_at)
SELECT md5(r.id::text || ':' || d.id::text)::uuid,r.id,d.id,d.media_id,d.kind,d.title,d.expires_at,m.sha256,d.status,d.reason,d.reviewer_id,d.reviewed_at
FROM organization_application_revision r
JOIN organization_evidence d ON d.organization_id=r.organization_id
    AND d.purpose='VERIFICATION'
    AND d.media_id::text=ANY(string_to_array(r.document_media_ids,','))
JOIN media_asset m ON m.id=d.media_id;

CREATE FUNCTION skillproof_guard_revision_evidence() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Revision evidence cannot be deleted' USING ERRCODE='23514'; END IF;
    IF (to_jsonb(NEW)-'status'-'reason'-'reviewer_id'-'reviewed_at')
       IS DISTINCT FROM (to_jsonb(OLD)-'status'-'reason'-'reviewer_id'-'reviewed_at')
       OR NOT EXISTS(SELECT 1 FROM organization_application_revision WHERE id=OLD.revision_id AND status='PENDING') THEN
        RAISE EXCEPTION 'Only review fields on a pending revision can change' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER revision_evidence_immutable BEFORE UPDATE OR DELETE ON organization_revision_evidence
FOR EACH ROW EXECUTE FUNCTION skillproof_guard_revision_evidence();

CREATE FUNCTION skillproof_guard_evidence_classification() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(NEW)-'status'-'reason'-'reviewer_id'-'reviewed_at')
       IS DISTINCT FROM (to_jsonb(OLD)-'status'-'reason'-'reviewer_id'-'reviewed_at') THEN
        RAISE EXCEPTION 'Evidence classification is immutable; upload and classify a replacement' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER evidence_classification_immutable BEFORE UPDATE ON organization_evidence
FOR EACH ROW EXECUTE FUNCTION skillproof_guard_evidence_classification();

-- Reopening is a narrowly defined PUBLISHED -> DRAFT transition, with no other mutation.
CREATE OR REPLACE FUNCTION skillproof_guard_assessment() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME='assessment' THEN
        IF OLD.status='PUBLISHED' THEN
            IF TG_OP='UPDATE' AND NEW.status='DRAFT'
                AND (to_jsonb(NEW)-'status')=(to_jsonb(OLD)-'status')
                AND EXISTS(SELECT 1 FROM course_version WHERE id=OLD.version_id AND status='DRAFT')
                AND NOT EXISTS(SELECT 1 FROM assessment_attempt WHERE assessment_id=OLD.id) THEN
                RETURN NEW;
            END IF;
            RAISE EXCEPTION 'Published assessment is immutable' USING ERRCODE='23514';
        END IF;
    ELSE
        IF EXISTS(SELECT 1 FROM assessment WHERE id=COALESCE(NEW.assessment_id,OLD.assessment_id) AND status='PUBLISHED') THEN
            RAISE EXCEPTION 'Published assessment questions are immutable' USING ERRCODE='23514';
        END IF;
    END IF;
    RETURN COALESCE(NEW,OLD);
END $$;

CREATE FUNCTION skillproof_guard_question_revision_duplicate() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE root_id uuid;
BEGIN
    SELECT question_id INTO root_id FROM question_version WHERE id=NEW.question_version_id;
    IF EXISTS(SELECT 1 FROM assessment_question aq JOIN question_version qv ON qv.id=aq.question_version_id
        WHERE aq.assessment_id=NEW.assessment_id AND qv.question_id=root_id
          AND (TG_OP='INSERT' OR aq.question_version_id<>OLD.question_version_id)) THEN
        RAISE EXCEPTION 'Only one revision of a question is allowed per assessment' USING ERRCODE='23514';
    END IF;
    IF EXISTS(SELECT 1 FROM question q JOIN question_bank b ON b.id=q.bank_id
              WHERE q.id=root_id AND (q.archived OR b.archived))
       AND NOT EXISTS(SELECT 1 FROM assessment_question previous
            JOIN assessment source ON source.id=previous.assessment_id
            JOIN course_version sv ON sv.id=source.version_id
            JOIN assessment target ON target.id=NEW.assessment_id
            JOIN course_version tv ON tv.id=target.version_id
            WHERE previous.question_version_id=NEW.question_version_id AND sv.course_id=tv.course_id
                AND sv.status IN ('PUBLISHED','ARCHIVED') AND source.status='PUBLISHED') THEN
        RAISE EXCEPTION 'Cannot attach an archived question or bank' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER assessment_unique_question_root BEFORE INSERT OR UPDATE ON assessment_question
FOR EACH ROW EXECUTE FUNCTION skillproof_guard_question_revision_duplicate();

ALTER TABLE assessment ADD CONSTRAINT assessment_required_official CHECK (NOT required_for_completion OR kind='OFFICIAL');

-- Discover the legacy unnamed status CHECK by its definition, not a PostgreSQL-generated name.
DO $$ DECLARE item record; BEGIN
    FOR item IN SELECT conname FROM pg_constraint
        WHERE conrelid='payment_order'::regclass AND contype='c'
          AND pg_get_constraintdef(oid) LIKE '%status%PENDING%PAID%FAILED%CANCELLED%'
    LOOP EXECUTE format('ALTER TABLE payment_order DROP CONSTRAINT %I',item.conname); END LOOP;
END $$;
ALTER TABLE payment_order ADD CONSTRAINT payment_order_status_allowed
    CHECK(status IN ('PENDING','PAID','FAILED','CANCELLED','EXPIRED'));
CREATE INDEX ix_payment_pending_expiry ON payment_order(expires_at) WHERE status='PENDING';

-- A settled result cannot be altered; EXPIRED may receive an authenticated, delayed provider result.
CREATE FUNCTION skillproof_guard_payment_settlement() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(NEW)-'status'-'provider_transaction'-'settled_at')
        IS DISTINCT FROM (to_jsonb(OLD)-'status'-'provider_transaction'-'settled_at')
        OR (OLD.status IN ('PAID','FAILED','CANCELLED') AND to_jsonb(NEW) IS DISTINCT FROM to_jsonb(OLD))
        OR (OLD.status='EXPIRED' AND NEW.status='PENDING') THEN
        RAISE EXCEPTION 'Payment amount and finalized provider result are immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER payment_settlement_final BEFORE UPDATE ON payment_order
FOR EACH ROW EXECUTE FUNCTION skillproof_guard_payment_settlement();

-- A finalized assessment cannot accept changed answers or result data.
CREATE FUNCTION skillproof_guard_attempt_final() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status IN ('SCORED','TIMED_OUT') AND to_jsonb(NEW) IS DISTINCT FROM to_jsonb(OLD) THEN
        RAISE EXCEPTION 'Final attempt is immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER attempt_result_final BEFORE UPDATE ON assessment_attempt FOR EACH ROW EXECUTE FUNCTION skillproof_guard_attempt_final();

CREATE FUNCTION skillproof_guard_answer_final() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS(SELECT 1 FROM assessment_attempt WHERE id=NEW.attempt_id AND status='IN_PROGRESS') THEN
        RAISE EXCEPTION 'Answers require an in-progress attempt' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER attempt_answer_final BEFORE UPDATE ON attempt_question FOR EACH ROW EXECUTE FUNCTION skillproof_guard_answer_final();

CREATE FUNCTION skillproof_guard_application_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(NEW)-'status'-'reviewer_user_id'-'review_reason'-'reviewed_at')
       IS DISTINCT FROM (to_jsonb(OLD)-'status'-'reviewer_user_id'-'review_reason'-'reviewed_at')
       OR (OLD.status<>'PENDING' AND to_jsonb(NEW) IS DISTINCT FROM to_jsonb(OLD)) THEN
        RAISE EXCEPTION 'Application snapshot is immutable and review decision is final' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER application_snapshot_final BEFORE UPDATE ON organization_application_revision
FOR EACH ROW EXECUTE FUNCTION skillproof_guard_application_snapshot();

ALTER TABLE course_version ADD COLUMN domain_tag varchar(80) NOT NULL DEFAULT 'general';
ALTER TABLE course_version ADD COLUMN difficulty varchar(16) NOT NULL DEFAULT 'UNSPECIFIED'
    CHECK(difficulty IN ('UNSPECIFIED','BEGINNER','INTERMEDIATE','ADVANCED'));
ALTER TABLE course_version ADD COLUMN skills jsonb NOT NULL DEFAULT '[]'::jsonb CHECK(jsonb_typeof(skills)='array' AND jsonb_array_length(skills)<=20);
ALTER TABLE course_version ADD COLUMN prerequisite_text varchar(1000) NOT NULL DEFAULT '';

CREATE TABLE learning_signal (
    id uuid PRIMARY KEY,
    learner_id uuid NOT NULL REFERENCES user_account(id),
    course_version_id uuid NOT NULL REFERENCES course_version(id),
    kind varchar(32) NOT NULL CHECK(kind IN ('ENROLLED','RESOURCE_COMPLETED','LESSON_COMPLETED','ASSESSMENT_FINALIZED','ASSIGNMENT_SUBMITTED','ASSIGNMENT_GRADED','COURSE_COMPLETED')),
    reference_id uuid NOT NULL,
    schema_version integer NOT NULL CHECK(schema_version=1),
    occurred_at timestamptz NOT NULL,
    details jsonb NOT NULL,
    UNIQUE(learner_id,course_version_id,kind,reference_id)
);
CREATE INDEX ix_learning_signal_learner_time ON learning_signal(learner_id,occurred_at);
CREATE INDEX ix_learning_signal_version_time ON learning_signal(course_version_id,occurred_at);
CREATE TRIGGER learning_signal_final BEFORE UPDATE OR DELETE ON learning_signal FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

