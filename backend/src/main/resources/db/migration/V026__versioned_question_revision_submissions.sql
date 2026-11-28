-- Keep edits to an approved question as reviewed, immutable versions of the same
-- question identity. Existing attempts continue to reference their pinned version.
ALTER TABLE question_contribution_item
  ADD COLUMN target_question_id uuid REFERENCES question(id) ON DELETE RESTRICT;

CREATE INDEX ix_question_contribution_target_review
  ON question_contribution_item(target_question_id)
  WHERE target_question_id IS NOT NULL;
