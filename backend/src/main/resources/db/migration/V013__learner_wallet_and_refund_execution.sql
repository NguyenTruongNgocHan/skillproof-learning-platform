-- V013 completes persistence needed for learner-owned certificate NFTs and
-- reliable asynchronous ZaloPay refund submission/reconciliation.
CREATE TABLE learner_wallet_binding (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  chain_id varchar(80) NOT NULL,
  wallet_address varchar(100) NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','VERIFIED','REVOKED')),
  challenge_hash varchar(128),
  challenge_expires_at timestamptz,
  verified_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(chain_id,wallet_address),
  UNIQUE(user_id,chain_id),
  CHECK((status='PENDING' AND challenge_hash IS NOT NULL) OR status<>'PENDING'),
  CHECK((status='VERIFIED' AND verified_at IS NOT NULL) OR status<>'VERIFIED')
);

ALTER TABLE payment_refund
  ADD COLUMN merchant_refund_id varchar(45),
  ADD COLUMN submission_status varchar(16) NOT NULL DEFAULT 'PENDING'
    CHECK(submission_status IN ('PENDING','SUBMITTED','FAILED')),
  ADD COLUMN attempts integer NOT NULL DEFAULT 0 CHECK(attempts>=0),
  ADD COLUMN next_attempt_at timestamptz NOT NULL DEFAULT now(),
  ADD COLUMN last_checked_at timestamptz,
  ADD COLUMN last_error text,
  ADD COLUMN provider_response jsonb NOT NULL DEFAULT '{}';
CREATE UNIQUE INDEX uq_payment_refund_merchant_id
  ON payment_refund(merchant_refund_id) WHERE merchant_refund_id IS NOT NULL;
CREATE INDEX ix_payment_refund_work
  ON payment_refund(status,submission_status,next_attempt_at)
  WHERE status='REQUESTED';
