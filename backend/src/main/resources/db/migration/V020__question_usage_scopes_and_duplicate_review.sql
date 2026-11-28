-- The question bank remains a single platform-wide bank. Private course/community
-- questions live in that bank with an explicit usage scope and cannot leak to battle.

ALTER TABLE question
  ADD COLUMN usage_scope varchar(20) NOT NULL DEFAULT 'GLOBAL'
    CHECK (usage_scope IN ('GLOBAL','COURSE_ONLY','COMMUNITY_ONLY')),
  ADD COLUMN scope_course_id uuid REFERENCES course(id) ON DELETE CASCADE,
  ADD COLUMN scope_community_content_id uuid REFERENCES community_content(id) ON DELETE CASCADE,
  ADD CONSTRAINT ck_question_usage_scope CHECK (
    (usage_scope='GLOBAL' AND scope_course_id IS NULL AND scope_community_content_id IS NULL) OR
    (usage_scope='COURSE_ONLY' AND scope_course_id IS NOT NULL AND scope_community_content_id IS NULL AND visibility='PRIVATE') OR
    (usage_scope='COMMUNITY_ONLY' AND scope_course_id IS NULL AND scope_community_content_id IS NOT NULL AND visibility='PRIVATE')
  );
CREATE INDEX ix_question_course_scope ON question(scope_course_id, status) WHERE usage_scope='COURSE_ONLY';
CREATE INDEX ix_question_community_scope ON question(scope_community_content_id, status) WHERE usage_scope='COMMUNITY_ONLY';

CREATE TABLE question_version_tag (
  question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE CASCADE,
  tag varchar(80) NOT NULL CHECK (length(btrim(tag)) BETWEEN 1 AND 80),
  normalized_tag varchar(80) GENERATED ALWAYS AS (lower(regexp_replace(btrim(tag), '\s+', ' ', 'g'))) STORED,
  PRIMARY KEY (question_version_id, normalized_tag)
);
CREATE INDEX ix_question_version_tag_lookup ON question_version_tag(normalized_tag, question_version_id);

ALTER TABLE question_contribution_item
  ADD COLUMN duplicate_status varchar(16) NOT NULL DEFAULT 'NOT_CHECKED'
    CHECK (duplicate_status IN ('NOT_CHECKED','NO_MATCH','MATCH_FOUND','CONFIRMED_DUPLICATE')),
  ADD COLUMN duplicate_checked_at timestamptz,
  ADD COLUMN duplicate_decision_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  ADD COLUMN duplicate_decision_reason text;

CREATE TABLE question_duplicate_candidate (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  contribution_item_id uuid NOT NULL REFERENCES question_contribution_item(id) ON DELETE CASCADE,
  existing_question_id uuid NOT NULL REFERENCES question(id) ON DELETE RESTRICT,
  existing_question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT,
  similarity_score numeric(5,4) NOT NULL CHECK (similarity_score BETWEEN 0 AND 1),
  matching_tags jsonb NOT NULL DEFAULT '[]'::jsonb,
  matching_keywords jsonb NOT NULL DEFAULT '[]'::jsonb,
  difficulty_matches boolean NOT NULL,
  decision varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (decision IN ('PENDING','NOT_DUPLICATE','DUPLICATE')),
  reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  review_reason text,
  created_at timestamptz NOT NULL DEFAULT now(),
  reviewed_at timestamptz,
  UNIQUE (contribution_item_id, existing_question_version_id)
);
CREATE INDEX ix_question_duplicate_review_queue ON question_duplicate_candidate(decision, similarity_score DESC);

CREATE FUNCTION guard_question_usage_scope() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE question_scope varchar(20);
DECLARE course_scope uuid;
DECLARE community_scope uuid;
DECLARE question_visibility varchar(16);
DECLARE course_target uuid;
DECLARE community_target uuid;
DECLARE question_ref uuid;
BEGIN
  question_ref := NEW.question_version_id;
  SELECT q.usage_scope, q.scope_course_id, q.scope_community_content_id, q.visibility
    INTO question_scope, course_scope, community_scope, question_visibility
    FROM question_version qv JOIN question q ON q.id=qv.question_id
    WHERE qv.id=question_ref;
  IF NOT FOUND THEN RAISE EXCEPTION 'Question version does not exist'; END IF;

  IF TG_TABLE_NAME='lesson_quiz_question' THEN
    SELECT cv.course_id INTO course_target
      FROM lesson_quiz lq JOIN course_lesson l ON l.id=lq.lesson_id
      JOIN course_module m ON m.id=l.module_id JOIN course_version cv ON cv.id=m.course_version_id
      WHERE lq.id=NEW.lesson_quiz_id;
  ELSIF TG_TABLE_NAME='assessment_question' THEN
    SELECT cv.course_id INTO course_target
      FROM assessment a JOIN course_version cv ON cv.id=a.course_version_id
      WHERE a.id=NEW.assessment_id;
  ELSIF TG_TABLE_NAME='community_revision_question' THEN
    SELECT r.content_id INTO community_target FROM community_content_revision r WHERE r.id=NEW.revision_id;
  ELSIF TG_TABLE_NAME='battle_question' THEN
    IF question_scope<>'GLOBAL' OR question_visibility<>'PUBLIC' THEN
      RAISE EXCEPTION 'Battle questions must come from the approved public question pool';
    END IF;
    RETURN NEW;
  END IF;

  IF question_scope='COURSE_ONLY' AND (course_target IS NULL OR course_target<>course_scope) THEN
    RAISE EXCEPTION 'Course-scoped question may only be used inside its source course';
  END IF;
  IF question_scope='COMMUNITY_ONLY' AND (community_target IS NULL OR community_target<>community_scope) THEN
    RAISE EXCEPTION 'Community-scoped question may only be used inside its source community content';
  END IF;
  RETURN NEW;
END $$;

CREATE TRIGGER trg_question_scope_lesson_quiz
  BEFORE INSERT OR UPDATE ON lesson_quiz_question FOR EACH ROW EXECUTE FUNCTION guard_question_usage_scope();
CREATE TRIGGER trg_question_scope_assessment
  BEFORE INSERT OR UPDATE ON assessment_question FOR EACH ROW EXECUTE FUNCTION guard_question_usage_scope();
CREATE TRIGGER trg_question_scope_community
  BEFORE INSERT OR UPDATE ON community_revision_question FOR EACH ROW EXECUTE FUNCTION guard_question_usage_scope();
CREATE TRIGGER trg_question_scope_battle
  BEFORE INSERT OR UPDATE ON battle_question FOR EACH ROW EXECUTE FUNCTION guard_question_usage_scope();
