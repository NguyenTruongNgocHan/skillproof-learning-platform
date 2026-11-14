ALTER TABLE payment_order
    ADD COLUMN provider varchar(16) NOT NULL DEFAULT 'VNPAY'
      CHECK (provider IN ('VNPAY', 'ZALOPAY', 'VOUCHER')),
    ADD COLUMN provider_reference varchar(40),
    ADD COLUMN checkout_url text,
    ADD CONSTRAINT payment_zalopay_reference_required
      CHECK (provider <> 'ZALOPAY' OR provider_reference IS NOT NULL),
    ADD CONSTRAINT payment_provider_reference_unique UNIQUE (provider, provider_reference);

DROP INDEX uq_payment_provider_transaction;
CREATE UNIQUE INDEX uq_payment_provider_transaction ON payment_order(provider, provider_transaction) WHERE status = 'PAID';

CREATE OR REPLACE FUNCTION skillproof_guard_payment_settlement() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(NEW)-'status'-'provider_transaction'-'settled_at'-'checkout_url')
        IS DISTINCT FROM (to_jsonb(OLD)-'status'-'provider_transaction'-'settled_at'-'checkout_url')
        OR (OLD.checkout_url IS NOT NULL AND NEW.checkout_url IS DISTINCT FROM OLD.checkout_url)
        OR (OLD.status IN ('PAID','FAILED','CANCELLED') AND to_jsonb(NEW) IS DISTINCT FROM to_jsonb(OLD))
        OR (OLD.status='EXPIRED' AND NEW.status='PENDING') THEN
        RAISE EXCEPTION 'Payment identity and finalized result are immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
