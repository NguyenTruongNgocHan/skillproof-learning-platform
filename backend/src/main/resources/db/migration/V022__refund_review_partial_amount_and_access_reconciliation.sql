-- Refunds are requested by learners, approved by an administrator, and only
-- become effective after the payment provider confirms settlement.
ALTER TABLE payment_refund
  ADD COLUMN review_status varchar(16) NOT NULL DEFAULT 'APPROVED'
    CHECK (review_status IN ('PENDING','APPROVED','REJECTED')),
  ADD COLUMN requested_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  ADD COLUMN reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  ADD COLUMN review_reason text,
  ADD COLUMN reviewed_at timestamptz;

-- Keep pre-existing/system initiated refunds executable. New learner requests
-- explicitly use PENDING and cannot be picked up by the provider worker.
ALTER TABLE payment_refund ALTER COLUMN review_status SET DEFAULT 'PENDING';
UPDATE payment_refund
  SET reviewed_at=COALESCE(settled_at,requested_at),
      review_reason=COALESCE(review_reason,'Existing provider refund retained during review workflow migration')
  WHERE review_status='APPROVED' AND reviewed_at IS NULL;
ALTER TABLE payment_refund DROP CONSTRAINT IF EXISTS payment_refund_amount_minor_check;
ALTER TABLE payment_refund ADD CONSTRAINT ck_payment_refund_amount_pending
  CHECK (amount_minor > 0 OR (amount_minor = 0 AND review_status = 'PENDING'));
ALTER TABLE payment_refund ADD CONSTRAINT ck_payment_refund_review_state
  CHECK ((review_status = 'PENDING' AND reviewed_at IS NULL) OR
         (review_status <> 'PENDING' AND reviewed_at IS NOT NULL));

DROP INDEX IF EXISTS uq_payment_refund_active_transaction;
CREATE UNIQUE INDEX uq_payment_refund_active_transaction
  ON payment_refund(payment_transaction_id)
  WHERE status='REQUESTED' AND review_status IN ('PENDING','APPROVED');
CREATE INDEX ix_payment_refund_review_queue
  ON payment_refund(review_status, requested_at) WHERE status='REQUESTED';

-- Prevent an administrator or concurrent request from refunding more than the
-- original paid order after accounting for already settled partial refunds.
CREATE OR REPLACE FUNCTION guard_refund_approval_amount() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE order_total bigint;
DECLARE settled_total bigint;
BEGIN
  IF NEW.review_status <> 'APPROVED' THEN RETURN NEW; END IF;
  IF NEW.amount_minor <= 0 THEN
    RAISE EXCEPTION 'An approved refund must have a positive amount';
  END IF;
  SELECT o.amount_minor INTO order_total
    FROM payment_transaction t JOIN payment_order o ON o.id=t.payment_order_id
    WHERE t.id=NEW.payment_transaction_id;
  SELECT COALESCE(sum(r.amount_minor),0) INTO settled_total
    FROM payment_refund r
    WHERE r.payment_transaction_id=NEW.payment_transaction_id
      AND r.status='SUCCEEDED' AND r.id<>NEW.id;
  IF NEW.amount_minor > order_total - settled_total THEN
    RAISE EXCEPTION 'Refund amount exceeds the remaining refundable balance';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_guard_refund_approval_amount
  BEFORE INSERT OR UPDATE OF amount_minor,review_status ON payment_refund
  FOR EACH ROW EXECUTE FUNCTION guard_refund_approval_amount();

-- Revoke course access only after full provider-confirmed refunds. Enrollment
-- remains as history with CANCELLED status; partial refunds preserve access.
CREATE OR REPLACE FUNCTION reconcile_refunded_order() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE order_id uuid;
DECLARE order_total bigint;
DECLARE settled_total bigint;
DECLARE order_kind varchar(20);
DECLARE learner uuid;
DECLARE version_id uuid;
BEGIN
  IF NEW.status <> 'SUCCEEDED' OR OLD.status = 'SUCCEEDED' THEN RETURN NEW; END IF;
  SELECT o.id,o.amount_minor,o.order_type,o.learner_id,o.course_version_id
    INTO order_id,order_total,order_kind,learner,version_id
    FROM payment_transaction t JOIN payment_order o ON o.id=t.payment_order_id
    WHERE t.id=NEW.payment_transaction_id;
  SELECT COALESCE(sum(amount_minor),0) INTO settled_total
    FROM payment_refund WHERE payment_transaction_id=NEW.payment_transaction_id AND status='SUCCEEDED';
  IF settled_total >= order_total THEN
    UPDATE payment_order SET status='REFUNDED' WHERE id=order_id AND status='PAID';
    UPDATE payment_transaction SET status='REFUNDED'
      WHERE id=NEW.payment_transaction_id AND status='SUCCEEDED';
    IF order_kind='COURSE_ACCESS' THEN
      UPDATE enrollment SET status='CANCELLED'
        WHERE learner_id=learner AND course_version_id=version_id
          AND status IN ('ACTIVE','SUSPENDED');
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_reconcile_refunded_order
  AFTER UPDATE OF status ON payment_refund
  FOR EACH ROW EXECUTE FUNCTION reconcile_refunded_order();

