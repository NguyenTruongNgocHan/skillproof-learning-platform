-- Fresh database only. Feature: talent_privacy_research
-- Talent: opt-in, minimal disclosure, organization-scoped invitations. Research: versioned signals.
CREATE TABLE learner_visibility(
  learner_id uuid PRIMARY KEY REFERENCES user_account(id),
  profile_visibility varchar(16) NOT NULL DEFAULT 'PRIVATE' CHECK(
    profile_visibility IN('PRIVATE', 'ORGANIZATIONS', 'PUBLIC')
  ),
  leaderboard_visible boolean NOT NULL DEFAULT false,
  contactable boolean NOT NULL DEFAULT false,
  share_learning boolean NOT NULL DEFAULT false,
  share_certificates boolean NOT NULL DEFAULT false,
  share_battle boolean NOT NULL DEFAULT false,
  share_activity boolean NOT NULL DEFAULT false,
  share_community boolean NOT NULL DEFAULT false,
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE talent_connection(
  id uuid PRIMARY KEY,
  organization_id uuid NOT NULL REFERENCES organization(id),
  organizer_id uuid NOT NULL REFERENCES user_account(id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  message varchar(2000) NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(
    status IN('PENDING', 'ACCEPTED', 'DECLINED', 'REVOKED')
  ),
  created_at timestamptz NOT NULL DEFAULT now(),
  decided_at timestamptz
);

CREATE UNIQUE INDEX talent_one_pending ON talent_connection(organization_id, learner_id)
WHERE
  status = 'PENDING';

CREATE TABLE learner_block(
  learner_id uuid NOT NULL REFERENCES user_account(id),
  organization_id uuid NOT NULL REFERENCES organization(id),
  PRIMARY KEY(learner_id, organization_id)
);

CREATE TABLE learning_goal(
  id uuid PRIMARY KEY,
  learner_id uuid NOT NULL REFERENCES user_account(id),
  skill_id uuid NOT NULL REFERENCES skill(id),
  target_level integer NOT NULL CHECK(
    target_level BETWEEN 1
    AND 5
  ),
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE interaction_event(
  id uuid PRIMARY KEY,
  learner_id uuid NOT NULL REFERENCES user_account(id),
  event_type varchar(40) NOT NULL,
  target_type varchar(32) NOT NULL,
  target_id uuid NOT NULL,
  revision_id uuid,
  source_event_id uuid NOT NULL UNIQUE,
  event_schema_version integer NOT NULL DEFAULT 1,
  origin varchar(24) NOT NULL DEFAULT 'REAL_PLATFORM' CHECK(origin IN('REAL_PLATFORM', 'SYNTHETIC')),
  occurred_at timestamptz NOT NULL,
  recorded_at timestamptz NOT NULL DEFAULT now(),
  context jsonb NOT NULL DEFAULT '{}'
);

CREATE TABLE recommendation_run(
  id uuid PRIMARY KEY,
  learner_id uuid NOT NULL REFERENCES user_account(id),
  model_key varchar(40) NOT NULL,
  model_version varchar(40) NOT NULL,
  feature_version varchar(40) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE recommendation_item(
  id uuid PRIMARY KEY,
  run_id uuid NOT NULL REFERENCES recommendation_run(id),
  revision_id uuid NOT NULL REFERENCES community_revision(id),
  rank integer NOT NULL CHECK(rank > 0),
  score numeric NOT NULL,
  UNIQUE(run_id, rank),
  UNIQUE(run_id, revision_id)
);

CREATE TRIGGER interaction_event_immutable BEFORE
UPDATE
  OR DELETE ON interaction_event FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TABLE community_visibility_event(
  id uuid PRIMARY KEY,
  content_id uuid NOT NULL REFERENCES community_content(id),
  status varchar(16) NOT NULL,
  occurred_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE FUNCTION capture_community_visibility() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF TG_OP = 'INSERT'
OR OLD.status IS DISTINCT
FROM
  NEW.status THEN
INSERT INTO
  community_visibility_event(id, content_id, status)
VALUES
(gen_random_uuid(), NEW.id, NEW.status);

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER community_visibility_history
AFTER
INSERT
  OR
UPDATE
  OF status ON community_content FOR EACH ROW EXECUTE FUNCTION capture_community_visibility();

CREATE TRIGGER community_visibility_immutable BEFORE
UPDATE
  OR DELETE ON community_visibility_event FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE INDEX research_event_cutoff ON interaction_event(occurred_at, recorded_at, id);

CREATE TABLE community_rating_event(
  id uuid PRIMARY KEY,
  content_id uuid NOT NULL REFERENCES community_content(id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  rating integer NOT NULL CHECK(
    rating BETWEEN 1
    AND 5
  ),
  occurred_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE FUNCTION capture_community_rating() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF TG_OP = 'INSERT'
OR OLD.rating IS DISTINCT
FROM
  NEW.rating THEN
INSERT INTO
  community_rating_event(id, content_id, learner_id, rating)
VALUES
(
    gen_random_uuid(),
    NEW.content_id,
    NEW.learner_id,
    NEW.rating
  );

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER community_rating_capture
AFTER
INSERT
  OR
UPDATE
  ON community_rating FOR EACH ROW EXECUTE FUNCTION capture_community_rating();

CREATE TRIGGER community_rating_event_immutable BEFORE
UPDATE
  OR DELETE ON community_rating_event FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();
