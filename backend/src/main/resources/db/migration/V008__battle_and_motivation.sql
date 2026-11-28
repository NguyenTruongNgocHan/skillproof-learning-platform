CREATE TABLE battle (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), mode varchar(20) NOT NULL CHECK(mode IN ('RANKED','CASUAL','PRACTICE')),
  status varchar(16) NOT NULL DEFAULT 'MATCHED' CHECK(status IN ('MATCHED','IN_PROGRESS','COMPLETED','CANCELLED','EXPIRED')),
  started_at timestamptz, ended_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE battle_matchmaking_entry (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  skill_id uuid REFERENCES skill(id) ON DELETE SET NULL, battle_id uuid REFERENCES battle(id) ON DELETE SET NULL,
  status varchar(16) NOT NULL DEFAULT 'QUEUED' CHECK(status IN ('QUEUED','MATCHED','CANCELLED','EXPIRED')),
  rating_at_queue numeric(10,2), queued_at timestamptz NOT NULL DEFAULT now(), matched_at timestamptz
);
CREATE UNIQUE INDEX uq_battle_queue_active_user ON battle_matchmaking_entry(user_id) WHERE status='QUEUED';
CREATE TABLE battle_participant (
  battle_id uuid NOT NULL REFERENCES battle(id) ON DELETE CASCADE, user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  final_score numeric(10,2), outcome varchar(16) CHECK(outcome IN ('WIN','LOSS','DRAW','ABANDONED')), joined_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(battle_id,user_id)
);
CREATE TABLE battle_question (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), battle_id uuid NOT NULL REFERENCES battle(id) ON DELETE CASCADE,
  question_version_id uuid NOT NULL REFERENCES question_version(id) ON DELETE RESTRICT, position integer NOT NULL CHECK(position>0), points numeric(8,2) NOT NULL DEFAULT 1 CHECK(points>0),
  UNIQUE(battle_id,position), UNIQUE(battle_id,question_version_id)
);
CREATE TABLE battle_answer (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), battle_question_id uuid NOT NULL REFERENCES battle_question(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, answer_snapshot jsonb NOT NULL DEFAULT '{}', is_correct boolean,
  response_ms integer CHECK(response_ms IS NULL OR response_ms>=0), submitted_at timestamptz NOT NULL DEFAULT now(), UNIQUE(battle_question_id,user_id)
);
CREATE TABLE player_rating_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  battle_id uuid NOT NULL REFERENCES battle(id) ON DELETE RESTRICT, rating_before numeric(10,2) NOT NULL, rating_after numeric(10,2) NOT NULL,
  rating_delta numeric(10,2) NOT NULL, calculated_at timestamptz NOT NULL DEFAULT now(), UNIQUE(user_id,battle_id)
);
CREATE TABLE motivation_period (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), period_key varchar(20) NOT NULL UNIQUE, starts_on date NOT NULL, ends_on date NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','CLOSED')), CHECK(ends_on>=starts_on)
);
CREATE TABLE motivation_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  period_id uuid NOT NULL REFERENCES motivation_period(id) ON DELETE RESTRICT, event_type varchar(32) NOT NULL,
  points_delta integer NOT NULL, source_type varchar(32) NOT NULL, source_id uuid NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now(), UNIQUE(user_id,event_type,source_type,source_id)
);
CREATE TABLE leaderboard_snapshot (
  period_id uuid NOT NULL REFERENCES motivation_period(id) ON DELETE RESTRICT, user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  rank_no integer NOT NULL CHECK(rank_no>0), points_total integer NOT NULL, computed_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(period_id,user_id), UNIQUE(period_id,rank_no)
);
