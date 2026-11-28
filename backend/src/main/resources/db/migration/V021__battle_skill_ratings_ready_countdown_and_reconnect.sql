-- Battle lifecycle and ratings are skill-specific. Existing global rating events
-- are retained as historical data; new ranked games write skill_id.

ALTER TABLE battle DROP CONSTRAINT IF EXISTS battle_status_check;
ALTER TABLE battle ADD CONSTRAINT ck_battle_status
  CHECK (status IN ('MATCHED','READY','COUNTDOWN','IN_PROGRESS','COMPLETED','CANCELLED','EXPIRED'));
ALTER TABLE battle ADD COLUMN skill_id uuid REFERENCES skill(id) ON DELETE RESTRICT;
ALTER TABLE battle ADD COLUMN ready_deadline_at timestamptz;
ALTER TABLE battle ADD COLUMN countdown_started_at timestamptz;
ALTER TABLE battle ADD COLUMN state_version bigint NOT NULL DEFAULT 0 CHECK (state_version >= 0);

UPDATE battle b
SET skill_id = (
  SELECT e.skill_id FROM battle_matchmaking_entry e
  WHERE e.battle_id=b.id AND e.skill_id IS NOT NULL
  ORDER BY e.queued_at LIMIT 1
)
WHERE b.skill_id IS NULL AND EXISTS (
  SELECT 1 FROM battle_matchmaking_entry e WHERE e.battle_id=b.id AND e.skill_id IS NOT NULL
);

ALTER TABLE battle_matchmaking_entry DROP CONSTRAINT IF EXISTS battle_matchmaking_entry_status_check;
ALTER TABLE battle_matchmaking_entry ADD CONSTRAINT ck_battle_queue_status
  CHECK (status IN ('QUEUED','MATCHED','CANCELLED','EXPIRED'));
ALTER TABLE battle_matchmaking_entry
  ADD COLUMN expires_at timestamptz,
  ADD COLUMN last_heartbeat_at timestamptz;
CREATE INDEX ix_battle_queue_match ON battle_matchmaking_entry(skill_id, status, queued_at);

ALTER TABLE battle_participant
  ADD COLUMN ready_at timestamptz,
  ADD COLUMN connection_state varchar(16) NOT NULL DEFAULT 'CONNECTED'
    CHECK (connection_state IN ('CONNECTED','DISCONNECTED','ABANDONED')),
  ADD COLUMN last_seen_at timestamptz NOT NULL DEFAULT now(),
  ADD COLUMN disconnected_at timestamptz,
  ADD COLUMN reconnect_deadline_at timestamptz;

ALTER TABLE player_rating_event ADD COLUMN skill_id uuid REFERENCES skill(id) ON DELETE RESTRICT;
UPDATE player_rating_event r SET skill_id=b.skill_id
FROM battle b WHERE b.id=r.battle_id AND r.skill_id IS NULL AND b.skill_id IS NOT NULL;

CREATE TABLE player_skill_rating (
  user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  skill_id uuid NOT NULL REFERENCES skill(id) ON DELETE RESTRICT,
  rating numeric(10,2) NOT NULL DEFAULT 1000 CHECK (rating >= 0),
  games_played integer NOT NULL DEFAULT 0 CHECK (games_played >= 0),
  wins integer NOT NULL DEFAULT 0 CHECK (wins >= 0 AND wins <= games_played),
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(user_id, skill_id)
);
INSERT INTO player_skill_rating(user_id,skill_id,rating,games_played,wins,updated_at)
SELECT r.user_id,r.skill_id,
  (array_agg(r.rating_after ORDER BY r.calculated_at DESC,r.id DESC))[1],
  count(*)::integer,
  count(*) FILTER (WHERE p.outcome='WIN')::integer,
  max(r.calculated_at)
FROM player_rating_event r
JOIN battle_participant p ON p.battle_id=r.battle_id AND p.user_id=r.user_id
WHERE r.skill_id IS NOT NULL
GROUP BY r.user_id,r.skill_id
ON CONFLICT(user_id,skill_id) DO UPDATE SET
  rating=EXCLUDED.rating,games_played=EXCLUDED.games_played,wins=EXCLUDED.wins,updated_at=EXCLUDED.updated_at;

CREATE INDEX ix_player_rating_skill_rank ON player_skill_rating(skill_id,rating DESC,user_id);
CREATE INDEX ix_battle_participant_reconnect ON battle_participant(battle_id,connection_state,reconnect_deadline_at);

CREATE FUNCTION guard_battle_skill_consistency() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE expected_skill uuid;
DECLARE question_skill_count integer;
BEGIN
  IF NEW.skill_id IS NULL THEN
    RAISE EXCEPTION 'A battle must identify its matchmaking skill';
  END IF;
  SELECT count(*) INTO question_skill_count
  FROM battle_question bq JOIN question_version_skill qvs ON qvs.question_version_id=bq.question_version_id
  WHERE bq.battle_id=NEW.id;
  IF question_skill_count > 0 AND EXISTS (
    SELECT 1 FROM battle_question bq
    WHERE NOT EXISTS (SELECT 1 FROM question_version_skill qvs
      WHERE qvs.question_version_id=bq.question_version_id AND qvs.skill_id=NEW.skill_id)
      AND EXISTS (SELECT 1 FROM question_version_skill qvs WHERE qvs.question_version_id=bq.question_version_id)
  ) THEN
    RAISE EXCEPTION 'Every tagged battle question must match the battle skill';
  END IF;
  RETURN NEW;
END $$;
CREATE CONSTRAINT TRIGGER ct_battle_skill_consistency
AFTER INSERT OR UPDATE OF skill_id ON battle DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION guard_battle_skill_consistency();

CREATE FUNCTION set_player_skill_rating_updated() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN NEW.updated_at := now(); RETURN NEW; END $$;
CREATE TRIGGER trg_player_skill_rating_updated BEFORE UPDATE ON player_skill_rating
FOR EACH ROW EXECUTE FUNCTION set_player_skill_rating_updated();
