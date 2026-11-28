-- Scope battle question validation to the battle row that fired the deferred trigger.
-- V021's original EXISTS query omitted bq.battle_id = NEW.id, so a battle could
-- fail because another battle in the same transaction used a different skill.
CREATE OR REPLACE FUNCTION guard_battle_skill_consistency() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE question_skill_count integer;
BEGIN
  IF NEW.skill_id IS NULL THEN
    RAISE EXCEPTION 'A battle must identify its matchmaking skill';
  END IF;

  SELECT count(*) INTO question_skill_count
  FROM battle_question bq
  JOIN question_version_skill qvs ON qvs.question_version_id = bq.question_version_id
  WHERE bq.battle_id = NEW.id;

  IF question_skill_count > 0 AND EXISTS (
    SELECT 1
    FROM battle_question bq
    WHERE bq.battle_id = NEW.id
      AND NOT EXISTS (
        SELECT 1
        FROM question_version_skill qvs
        WHERE qvs.question_version_id = bq.question_version_id
          AND qvs.skill_id = NEW.skill_id
      )
      AND EXISTS (
        SELECT 1
        FROM question_version_skill qvs
        WHERE qvs.question_version_id = bq.question_version_id
      )
  ) THEN
    RAISE EXCEPTION 'Every tagged battle question must match the battle skill';
  END IF;

  RETURN NEW;
END;
$$;
