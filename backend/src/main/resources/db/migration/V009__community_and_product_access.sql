-- Fresh database only. Feature: community_product_access
-- Community owns standalone practice; Access owns grants/applications/invitations.
CREATE TABLE community_content(
  id uuid PRIMARY KEY,
  creator_id uuid NOT NULL REFERENCES user_account(id),
  title varchar(180) NOT NULL,
  status varchar(16) NOT NULL CHECK(
    status IN('DRAFT', 'PUBLISHED', 'UNPUBLISHED', 'REMOVED')
  ),
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE community_revision(
  id uuid PRIMARY KEY,
  content_id uuid NOT NULL REFERENCES community_content(id),
  revision_no integer NOT NULL,
  description varchar(4000) NOT NULL,
  skill_id uuid NOT NULL REFERENCES skill(id),
  difficulty integer NOT NULL CHECK(
    difficulty BETWEEN 1
    AND 5
  ),
  duration_seconds integer NOT NULL CHECK(
    duration_seconds BETWEEN 60
    AND 14400
  ),
  price_vnd bigint NOT NULL CHECK(
    price_vnd = 0
    OR price_vnd BETWEEN 5000
    AND 1000000000
  ),
  license varchar(200) NOT NULL,
  published_at timestamptz,
  UNIQUE(content_id, revision_no)
);

CREATE TABLE community_question(
  revision_id uuid NOT NULL REFERENCES community_revision(id),
  question_version_id uuid NOT NULL REFERENCES question_version(id),
  position integer NOT NULL CHECK(position > 0),
  PRIMARY KEY(revision_id, question_version_id),
  UNIQUE(revision_id, position)
);

CREATE TABLE community_attempt(
  id uuid PRIMARY KEY,
  revision_id uuid NOT NULL REFERENCES community_revision(id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  started_at timestamptz NOT NULL,
  deadline_at timestamptz NOT NULL,
  finished_at timestamptz,
  score_percent integer CHECK(
    score_percent BETWEEN 0
    AND 100
  )
);

CREATE TABLE community_answer(
  attempt_id uuid NOT NULL REFERENCES community_attempt(id),
  question_version_id uuid NOT NULL REFERENCES question_version(id),
  selected_option_id uuid NOT NULL,
  PRIMARY KEY(attempt_id, question_version_id),
  FOREIGN KEY(selected_option_id, question_version_id) REFERENCES question_option(id, question_version_id)
);

CREATE TABLE community_rating(
  content_id uuid NOT NULL REFERENCES community_content(id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  rating integer NOT NULL CHECK(
    rating BETWEEN 1
    AND 5
  ),
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(content_id, learner_id)
);

CREATE TABLE community_report(
  id uuid PRIMARY KEY,
  content_id uuid NOT NULL REFERENCES community_content(id),
  reporter_id uuid NOT NULL REFERENCES user_account(id),
  reason varchar(2000) NOT NULL,
  status varchar(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN('PENDING', 'RESOLVED')),
  moderator_id uuid REFERENCES user_account(id),
  resolution varchar(2000),
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE access_policy_v2(
  product_type varchar(20) NOT NULL,
  product_id uuid NOT NULL,
  mode varchar(24) NOT NULL CHECK(
    mode IN(
      'PUBLIC_FREE',
      'PAID',
      'INVITE_ONLY',
      'APPLICATION_REQUIRED'
    )
  ),
  updated_by uuid NOT NULL REFERENCES user_account(id),
  PRIMARY KEY(product_type, product_id)
);

CREATE TABLE access_request(
  id uuid PRIMARY KEY,
  organization_id uuid NOT NULL REFERENCES organization(id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  product_type varchar(20) NOT NULL,
  product_id uuid NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN('PENDING', 'APPROVED', 'REJECTED')),
  note varchar(1000) NOT NULL,
  decided_by uuid REFERENCES user_account(id),
  decided_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX access_request_pending ON access_request(learner_id, product_type, product_id)
WHERE
  status = 'PENDING';

CREATE TABLE learner_access_invitation(
  id uuid PRIMARY KEY,
  organization_id uuid NOT NULL REFERENCES organization(id),
  email varchar(320) NOT NULL,
  product_type varchar(20) NOT NULL,
  product_id uuid NOT NULL,
  token_hash varchar(64) UNIQUE NOT NULL,
  invited_by uuid NOT NULL REFERENCES user_account(id),
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN('PENDING', 'ACCEPTED', 'REVOKED')),
  expires_at timestamptz NOT NULL,
  accepted_by uuid REFERENCES user_account(id),
  created_at timestamptz NOT NULL DEFAULT now()
);

DO $$ DECLARE c record;

BEGIN FOR c IN
SELECT
  conname,
  conrelid :: regclass tbl
FROM
  pg_constraint
WHERE
  conrelid IN(
    'access_grant' :: regclass,
    'payment_order' :: regclass
  )
  AND contype = 'c'
  AND pg_get_constraintdef(oid) LIKE '%product_type%' LOOP EXECUTE format(
    'ALTER TABLE %s DROP CONSTRAINT %I',
    c.tbl,
    c.conname
  );

END LOOP;

END $$;

ALTER TABLE
  access_grant
ADD
  CONSTRAINT access_product_types CHECK(
    product_type IN('COURSE', 'CERTIFICATION', 'RESOURCE', 'COMMUNITY')
  );

ALTER TABLE
  payment_order
ADD
  CONSTRAINT payment_product_types CHECK(
    product_type IN('COURSE', 'CERTIFICATION', 'RESOURCE', 'COMMUNITY')
  );

CREATE
OR REPLACE FUNCTION skillproof_guard_product() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF (
  NEW.product_type IN('COURSE', 'CERTIFICATION')
  AND NOT EXISTS(
    SELECT
      1
    FROM
      course_version
    WHERE
      id = NEW.product_id
  )
)
OR (
  NEW.product_type = 'RESOURCE'
  AND NOT EXISTS(
    SELECT
      1
    FROM
      library_resource
    WHERE
      id = NEW.product_id
  )
)
OR (
  NEW.product_type = 'COMMUNITY'
  AND NOT EXISTS(
    SELECT
      1
    FROM
      community_revision
    WHERE
      id = NEW.product_id
  )
) THEN RAISE EXCEPTION 'Product missing';

END IF;

RETURN NEW;

END $$;

CREATE FUNCTION guard_community_revision() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF TG_TABLE_NAME = 'community_revision' THEN IF OLD.published_at IS NOT NULL THEN RAISE EXCEPTION 'Published revision immutable';

END IF;

ELSE IF EXISTS(
  SELECT
    1
  FROM
    community_revision
  WHERE
    id = coalesce(NEW.revision_id, OLD.revision_id)
    AND published_at IS NOT NULL
) THEN RAISE EXCEPTION 'Published question membership immutable';

END IF;

END IF;

RETURN coalesce(NEW, OLD);

END $$;

CREATE TRIGGER community_revision_frozen BEFORE
UPDATE
  OR DELETE ON community_revision FOR EACH ROW EXECUTE FUNCTION guard_community_revision();

CREATE TRIGGER community_questions_frozen BEFORE
INSERT
  OR
UPDATE
  OR DELETE ON community_question FOR EACH ROW EXECUTE FUNCTION guard_community_revision();

CREATE UNIQUE INDEX community_one_active_attempt ON community_attempt(learner_id, revision_id)
WHERE
  finished_at IS NULL;

CREATE FUNCTION guard_community_answer() RETURNS trigger LANGUAGE plpgsql AS $$ DECLARE a community_attempt;

BEGIN
SELECT
  * INTO a
FROM
  community_attempt
WHERE
  id = NEW.attempt_id FOR
UPDATE
;

IF a.finished_at IS NOT NULL
OR a.deadline_at <= clock_timestamp() THEN RAISE EXCEPTION 'Practice attempt closed';

END IF;

IF NOT EXISTS(
  SELECT
    1
  FROM
    community_question
  WHERE
    revision_id = a.revision_id
    AND question_version_id = NEW.question_version_id
) THEN RAISE EXCEPTION 'Question outside practice';

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER community_answer_context BEFORE
INSERT
  OR
UPDATE
  ON community_answer FOR EACH ROW EXECUTE FUNCTION guard_community_answer();

CREATE FUNCTION guard_community_attempt_final() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF OLD.finished_at IS NOT NULL
AND to_jsonb(OLD) IS DISTINCT
FROM
  to_jsonb(NEW) THEN RAISE EXCEPTION 'Practice result final';

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER community_attempt_final BEFORE
UPDATE
  ON community_attempt FOR EACH ROW EXECUTE FUNCTION guard_community_attempt_final();

ALTER TABLE
  community_content
ADD
  COLUMN kind varchar(12) NOT NULL DEFAULT 'QUIZ' CHECK(kind IN('QUIZ', 'MOCK'));
