-- Scores are immutable events. A monthly reset changes the selected period, never deletes history.
ALTER TABLE motivation_event
    ADD COLUMN scoring_at timestamptz NOT NULL DEFAULT now();

CREATE INDEX ix_motivation_scoring_period
    ON motivation_event(scoring_at, learner_id, kind);

CREATE INDEX ix_learning_signal_activity_window
    ON learning_signal(learner_id, occurred_at DESC, kind);
