CREATE TABLE motivation_event (
    learner_id uuid NOT NULL REFERENCES user_account(id),
    source_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind IN (
        'COURSE_COMPLETED', 'BATTLE_PARTICIPATED', 'BATTLE_WON', 'BATTLE_INVALIDATED'
    )),
    points integer NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (learner_id, kind, source_id),
    CHECK ((kind = 'BATTLE_INVALIDATED' AND points < 0)
        OR (kind <> 'BATTLE_INVALIDATED' AND points > 0))
);

CREATE INDEX ix_motivation_event_learner_time
    ON motivation_event(learner_id, occurred_at DESC);

CREATE TRIGGER motivation_event_immutable BEFORE UPDATE OR DELETE ON motivation_event
    FOR EACH ROW EXECUTE FUNCTION skillproof_immutable_audit_evidence();
CREATE TABLE question_contribution (
    id uuid PRIMARY KEY,
    contributor_id uuid NOT NULL REFERENCES user_account(id),
    skill_id uuid NOT NULL REFERENCES skill(id),
    difficulty smallint NOT NULL CHECK (difficulty BETWEEN 1 AND 5),
    stem varchar(2000) NOT NULL CHECK (length(trim(stem)) > 0),
    normalized_stem text NOT NULL,
    options jsonb NOT NULL CHECK (jsonb_typeof(options) = 'array'),
    explanation text NOT NULL,
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','DUPLICATE')),
    created_at timestamptz NOT NULL DEFAULT now(),
    reviewer_id uuid REFERENCES user_account(id),
    review_reason text,
    reviewed_at timestamptz,
    CHECK ((status = 'PENDING' AND reviewed_at IS NULL AND reviewer_id IS NULL AND review_reason IS NULL)
        OR (status <> 'PENDING' AND reviewed_at IS NOT NULL AND reviewer_id IS NOT NULL AND review_reason IS NOT NULL))
);
CREATE INDEX ix_question_contribution_stem ON question_contribution(normalized_stem);
CREATE INDEX ix_question_contribution_review ON question_contribution(status, skill_id, difficulty, created_at, id);
CREATE INDEX ix_question_contribution_owner ON question_contribution(contributor_id, created_at, id);
ALTER TABLE question_contribution
    ADD COLUMN source_revision_id uuid UNIQUE REFERENCES question_version(id),
    ADD COLUMN approved_revision_id uuid UNIQUE REFERENCES question_version(id),
    ADD COLUMN battle_allowed boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT question_contribution_approved_revision
      CHECK ((status = 'APPROVED') = (approved_revision_id IS NOT NULL)) NOT VALID;

CREATE INDEX ix_question_contribution_battle
    ON question_contribution(skill_id, approved_revision_id)
    WHERE status = 'APPROVED' AND battle_allowed;

ALTER TABLE motivation_event DROP CONSTRAINT motivation_event_kind_check;
ALTER TABLE motivation_event ADD CONSTRAINT motivation_event_kind_check CHECK (kind IN (
    'COURSE_COMPLETED', 'BATTLE_PARTICIPATED', 'BATTLE_WON', 'BATTLE_INVALIDATED',
    'QUESTION_APPROVED'
));
