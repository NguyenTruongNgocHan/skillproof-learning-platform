-- Fresh database only. Feature: taxonomy_question_media_course_detail
-- Taxonomy and Quiz modules: immutable released metadata, scoped media and shared skill identity.
CREATE TABLE skill_domain(
  id uuid PRIMARY KEY,
  code varchar(80) UNIQUE NOT NULL,
  name varchar(180) NOT NULL,
  active boolean NOT NULL DEFAULT true
);

CREATE TABLE skill(
  id uuid PRIMARY KEY,
  domain_id uuid NOT NULL REFERENCES skill_domain(id),
  code varchar(100) UNIQUE NOT NULL,
  name varchar(180) NOT NULL,
  active boolean NOT NULL DEFAULT true
);

CREATE TABLE question_revision_detail(
  revision_id uuid PRIMARY KEY REFERENCES question_version(id),
  state varchar(12) NOT NULL DEFAULT 'RELEASED' CHECK(state IN('DRAFT', 'RELEASED')),
  response_type varchar(20) NOT NULL DEFAULT 'SINGLE_CHOICE' CHECK(response_type = 'SINGLE_CHOICE'),
  skill_id uuid REFERENCES skill(id),
  difficulty integer NOT NULL DEFAULT 1 CHECK(
    difficulty BETWEEN 1
    AND 5
  ),
  explanation text NOT NULL DEFAULT '',
  min_seconds integer CHECK(min_seconds > 0),
  max_seconds integer CHECK(max_seconds > 0),
  created_by uuid REFERENCES user_account(id),
  updated_by uuid REFERENCES user_account(id),
  updated_at timestamptz NOT NULL DEFAULT now(),
  released_by uuid REFERENCES user_account(id),
  released_at timestamptz,
  lock_version bigint NOT NULL DEFAULT 0,
  battle_enabled boolean NOT NULL DEFAULT false,
  community_enabled boolean NOT NULL DEFAULT false,
  base_revision_id uuid REFERENCES question_version(id),
  CHECK(
    min_seconds IS NULL
    OR max_seconds IS NULL
    OR min_seconds <= max_seconds
  )
);

INSERT INTO
  question_revision_detail(revision_id, state, released_at)
SELECT
  id,
  'RELEASED',
  created_at
FROM
  question_version;

CREATE TABLE question_active_revision(
  question_id uuid PRIMARY KEY REFERENCES question(id),
  revision_id uuid NOT NULL REFERENCES question_version(id)
);

INSERT INTO
  question_active_revision
SELECT
  DISTINCT ON(question_id) question_id,
  id
FROM
  question_version
ORDER BY
  question_id,
  version_no DESC;

CREATE FUNCTION guard_revision_detail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF OLD.state = 'RELEASED' THEN RAISE EXCEPTION 'Released question metadata is immutable';

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER question_detail_immutable BEFORE
UPDATE
  OR DELETE ON question_revision_detail FOR EACH ROW EXECUTE FUNCTION guard_revision_detail();

ALTER TABLE
  media_asset
ADD
  COLUMN question_revision_id uuid REFERENCES question_version(id);

ALTER TABLE
  media_asset DROP CONSTRAINT media_scope_allowed;

ALTER TABLE
  media_asset
ADD
  CONSTRAINT media_scope_allowed CHECK(
    scope IN(
      'AVATAR',
      'ORGANIZATION',
      'ISSUER',
      'BRAND',
      'COURSE_COVER',
      'RESOURCE',
      'LIBRARY',
      'SUBMISSION',
      'QUESTION'
    )
  );

ALTER TABLE
  media_asset DROP CONSTRAINT media_target_allowed;

ALTER TABLE
  media_asset
ADD
  CONSTRAINT media_target_allowed CHECK(
    (
      scope = 'QUESTION'
      AND question_revision_id IS NOT NULL
      AND num_nonnulls(
        organization_id,
        resource_id,
        library_resource_id,
        submission_id,
        course_id
      ) = 0
    )
    OR (
      scope <> 'QUESTION'
      AND question_revision_id IS NULL
      AND (
        (
          scope = 'AVATAR'
          AND num_nonnulls(
            organization_id,
            resource_id,
            library_resource_id,
            submission_id
          ) = 0
        )
        OR (
          scope IN('ORGANIZATION', 'ISSUER', 'BRAND')
          AND organization_id IS NOT NULL
          AND num_nonnulls(resource_id, library_resource_id, submission_id) = 0
        )
        OR (
          scope = 'COURSE_COVER'
          AND course_id IS NOT NULL
          AND num_nonnulls(
            organization_id,
            resource_id,
            library_resource_id,
            submission_id
          ) = 0
        )
        OR (
          scope = 'RESOURCE'
          AND resource_id IS NOT NULL
          AND num_nonnulls(
            organization_id,
            library_resource_id,
            submission_id
          ) = 0
        )
        OR (
          scope = 'LIBRARY'
          AND library_resource_id IS NOT NULL
          AND num_nonnulls(organization_id, resource_id, submission_id) = 0
        )
        OR (
          scope = 'SUBMISSION'
          AND submission_id IS NOT NULL
          AND num_nonnulls(organization_id, resource_id, library_resource_id) = 0
        )
      )
    )
  );

CREATE TABLE question_attachment(
  id uuid PRIMARY KEY,
  revision_id uuid NOT NULL REFERENCES question_version(id),
  media_id uuid NOT NULL REFERENCES media_asset(id),
  option_id uuid REFERENCES question_option(id),
  purpose varchar(16) NOT NULL CHECK(purpose IN('PROMPT', 'OPTION', 'EXPLANATION')),
  alt_text varchar(1000) NOT NULL DEFAULT '',
  UNIQUE(revision_id, media_id),
  CHECK((purpose = 'OPTION') =(option_id IS NOT NULL))
);

CREATE TABLE course_skill(
  version_id uuid NOT NULL REFERENCES course_version(id),
  skill_id uuid NOT NULL REFERENCES skill(id),
  weight numeric NOT NULL CHECK(
    weight > 0
    AND weight <= 1
  ),
  PRIMARY KEY(version_id, skill_id)
);

ALTER TABLE
  course_module
ADD
  COLUMN objective text NOT NULL DEFAULT '';

ALTER TABLE
  course_lesson
ADD
  COLUMN objective text NOT NULL DEFAULT '';

ALTER TABLE
  course_lesson
ADD
  COLUMN estimated_minutes integer CHECK(estimated_minutes > 0);

CREATE FUNCTION guard_attachment_revision() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF EXISTS(
  SELECT
    1
  FROM
    question_revision_detail
  WHERE
    revision_id = coalesce(NEW.revision_id, OLD.revision_id)
    AND state = 'RELEASED'
) THEN RAISE EXCEPTION 'Released attachments immutable';

END IF;

IF TG_OP <> 'DELETE'
AND NOT EXISTS(
  SELECT
    1
  FROM
    media_asset m
  WHERE
    m.id = NEW.media_id
    AND m.scope = 'QUESTION'
    AND m.question_revision_id = NEW.revision_id
) THEN RAISE EXCEPTION 'Attachment scope mismatch';

END IF;

IF TG_OP <> 'DELETE'
AND NEW.option_id IS NOT NULL
AND NOT EXISTS(
  SELECT
    1
  FROM
    question_option
  WHERE
    id = NEW.option_id
    AND question_version_id = NEW.revision_id
) THEN RAISE EXCEPTION 'Option revision mismatch';

END IF;

RETURN coalesce(NEW, OLD);

END $$;

CREATE TRIGGER question_attachment_guard BEFORE
INSERT
  OR
UPDATE
  OR DELETE ON question_attachment FOR EACH ROW EXECUTE FUNCTION guard_attachment_revision();

CREATE FUNCTION guard_released_question_payload() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE target uuid;

BEGIN target :=CASE
  WHEN TG_TABLE_NAME = 'question_option' THEN coalesce(NEW.question_version_id, OLD.question_version_id)
  ELSE coalesce(NEW.id, OLD.id)
END;

IF EXISTS(
  SELECT
    1
  FROM
    question_revision_detail
  WHERE
    revision_id = target
    AND state = 'RELEASED'
) THEN RAISE EXCEPTION 'Released question payload immutable';

END IF;

RETURN coalesce(NEW, OLD);

END $$;

CREATE TRIGGER released_question_payload BEFORE
UPDATE
  OR DELETE ON question_version FOR EACH ROW EXECUTE FUNCTION guard_released_question_payload();

CREATE TRIGGER released_question_options BEFORE
INSERT
  OR
UPDATE
  OR DELETE ON question_option FOR EACH ROW EXECUTE FUNCTION guard_released_question_payload();

CREATE FUNCTION guard_active_question_revision() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NOT EXISTS(
  SELECT
    1
  FROM
    question_version v
    LEFT JOIN question_revision_detail d ON d.revision_id = v.id
  WHERE
    v.id = NEW.revision_id
    AND v.question_id = NEW.question_id
    AND coalesce(d.state, 'RELEASED') = 'RELEASED'
) THEN RAISE EXCEPTION 'Active revision must belong to question and be released';

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER active_question_revision_guard BEFORE
INSERT
  OR
UPDATE
  ON question_active_revision FOR EACH ROW EXECUTE FUNCTION guard_active_question_revision();

CREATE FUNCTION guard_course_skill_draft() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN PERFORM skillproof_require_draft(coalesce(NEW.version_id, OLD.version_id));

RETURN coalesce(NEW, OLD);

END $$;

CREATE TRIGGER course_skill_draft BEFORE
INSERT
  OR
UPDATE
  OR DELETE ON course_skill FOR EACH ROW EXECUTE FUNCTION guard_course_skill_draft();

CREATE FUNCTION guard_lesson_objective() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE v uuid;

BEGIN
SELECT
  version_id INTO v
FROM
  course_module
WHERE
  id = coalesce(NEW.module_id, OLD.module_id);

PERFORM skillproof_require_draft(v);

RETURN coalesce(NEW, OLD);

END $$;

CREATE TRIGGER lesson_objective_draft BEFORE
UPDATE
  OF objective,
  estimated_minutes ON course_lesson FOR EACH ROW EXECUTE FUNCTION guard_lesson_objective();

CREATE TABLE course_version_authorship(
  version_id uuid PRIMARY KEY REFERENCES course_version(id),
  created_by uuid REFERENCES user_account(id),
  updated_by uuid REFERENCES user_account(id),
  updated_at timestamptz DEFAULT now()
);

INSERT INTO
  course_version_authorship(version_id, updated_at)
SELECT
  id,
  NULL
FROM
  course_version;

ALTER TABLE
  question_bank
ADD
  COLUMN description varchar(4000) NOT NULL DEFAULT '';

ALTER TABLE
  question_bank
ADD
  COLUMN updated_by uuid REFERENCES user_account(id);

ALTER TABLE
  question_bank
ADD
  COLUMN updated_at timestamptz;
