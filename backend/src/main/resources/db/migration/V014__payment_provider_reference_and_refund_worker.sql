ALTER TABLE payment_transaction ADD COLUMN provider_reference varchar(160);
CREATE INDEX ix_payment_transaction_provider_reference
  ON payment_transaction(provider,provider_reference) WHERE provider_reference IS NOT NULL;

ALTER TABLE payment_refund DROP CONSTRAINT IF EXISTS payment_refund_submission_status_check;
ALTER TABLE payment_refund ADD CONSTRAINT ck_payment_refund_submission_status
  CHECK(submission_status IN('PENDING','PROCESSING','SUBMITTED','FAILED'));

CREATE INDEX ix_payment_refund_reconciliation
  ON payment_refund(submission_status,last_checked_at) WHERE status='REQUESTED';
CREATE UNIQUE INDEX uq_payment_refund_active_transaction
  ON payment_refund(payment_transaction_id) WHERE status IN('REQUESTED','SUCCEEDED');
