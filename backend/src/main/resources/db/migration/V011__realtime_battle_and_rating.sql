-- Fresh database only. Feature: realtime_battle_rating
-- Realtime module: durable snapshots, at-most-once answers/results/rating effects.
CREATE TABLE battle_session(
  id uuid PRIMARY KEY,
  skill_id uuid NOT NULL REFERENCES skill(id),
  season varchar(16) NOT NULL,
  status varchar(16) NOT NULL CHECK(
    status IN(
      'MATCHED',
      'READY',
      'COUNTDOWN',
      'RUNNING',
      'FINISHED'
    )
  ),
  sequence bigint NOT NULL DEFAULT 0,
  round_no integer NOT NULL DEFAULT 0,
  question_seconds integer NOT NULL CHECK(question_seconds > 0),
  question_count integer NOT NULL CHECK(question_count > 0),
  ruleset varchar(100) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  last_tick_at timestamptz NOT NULL DEFAULT now(),
  starts_at timestamptz,
  finished_at timestamptz
);

CREATE TABLE battle_participant(
  battle_id uuid NOT NULL REFERENCES battle_session(id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  ready boolean NOT NULL DEFAULT false,
  disconnected_at timestamptz,
  initial_rating integer NOT NULL,
  PRIMARY KEY(battle_id, learner_id)
);

CREATE TABLE battle_reservation(
  learner_id uuid PRIMARY KEY REFERENCES user_account(id),
  skill_id uuid NOT NULL REFERENCES skill(id),
  battle_id uuid REFERENCES battle_session(id),
  queued_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE battle_question(
  battle_id uuid NOT NULL REFERENCES battle_session(id),
  position integer NOT NULL CHECK(position > 0),
  question_version_id uuid NOT NULL REFERENCES question_version(id),
  PRIMARY KEY(battle_id, position),
  UNIQUE(battle_id, question_version_id)
);

CREATE TABLE battle_answer(
  battle_id uuid NOT NULL,
  learner_id uuid NOT NULL,
  position integer NOT NULL,
  submission_id uuid NOT NULL,
  question_version_id uuid NOT NULL,
  option_id uuid NOT NULL,
  correct boolean NOT NULL,
  points integer NOT NULL CHECK(points IN(0, 100)),
  received_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(battle_id, learner_id, position),
  UNIQUE(learner_id, submission_id),
  FOREIGN KEY(battle_id, learner_id) REFERENCES battle_participant(battle_id, learner_id),
  FOREIGN KEY(battle_id, position) REFERENCES battle_question(battle_id, position),
  FOREIGN KEY(option_id, question_version_id) REFERENCES question_option(id, question_version_id)
);

CREATE TABLE battle_result(
  battle_id uuid PRIMARY KEY REFERENCES battle_session(id),
  status varchar(8) NOT NULL CHECK(status IN('VALID', 'VOID')),
  winner_id uuid REFERENCES user_account(id),
  reason varchar(100) NOT NULL,
  finalized_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE battle_rating(
  learner_id uuid NOT NULL REFERENCES user_account(id),
  skill_id uuid NOT NULL REFERENCES skill(id),
  season varchar(16) NOT NULL,
  rating integer NOT NULL DEFAULT 1000 CHECK(rating >= 0),
  battle_count integer NOT NULL DEFAULT 0,
  PRIMARY KEY(learner_id, skill_id, season)
);

CREATE TABLE battle_rating_history(
  battle_id uuid NOT NULL REFERENCES battle_result(battle_id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  skill_id uuid NOT NULL REFERENCES skill(id),
  season varchar(16) NOT NULL,
  old_rating integer NOT NULL,
  new_rating integer NOT NULL,
  PRIMARY KEY(battle_id, learner_id)
);

CREATE FUNCTION guard_battle_answer() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NOT EXISTS(
  SELECT
    1
  FROM
    battle_question
  WHERE
    battle_id = NEW.battle_id
    AND position = NEW.position
    AND question_version_id = NEW.question_version_id
) THEN RAISE EXCEPTION 'Battle question mismatch';

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER battle_answer_scope BEFORE
INSERT
  ON battle_answer FOR EACH ROW EXECUTE FUNCTION guard_battle_answer();

CREATE TRIGGER battle_answer_immutable BEFORE
UPDATE
  OR DELETE ON battle_answer FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TRIGGER battle_result_immutable BEFORE
UPDATE
  OR DELETE ON battle_result FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TRIGGER battle_rating_history_immutable BEFORE
UPDATE
  OR DELETE ON battle_rating_history FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TABLE battle_moderation(
  battle_id uuid PRIMARY KEY REFERENCES battle_result(battle_id),
  admin_id uuid NOT NULL REFERENCES user_account(id),
  reason varchar(1000) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE battle_rating_adjustment(
  id uuid PRIMARY KEY,
  battle_id uuid NOT NULL REFERENCES battle_moderation(battle_id),
  learner_id uuid NOT NULL REFERENCES user_account(id),
  skill_id uuid NOT NULL REFERENCES skill(id),
  season varchar(16) NOT NULL,
  old_rating integer NOT NULL,
  new_rating integer NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(battle_id, learner_id)
);

CREATE TRIGGER battle_moderation_immutable BEFORE
UPDATE
  OR DELETE ON battle_moderation FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();

CREATE TRIGGER battle_adjustment_immutable BEFORE
UPDATE
  OR DELETE ON battle_rating_adjustment FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();
