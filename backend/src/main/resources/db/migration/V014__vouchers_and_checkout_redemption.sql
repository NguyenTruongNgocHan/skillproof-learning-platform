-- Fresh database only. Feature: checkout_voucher_redemption
-- One exact product/version per voucher. Discounts are immutable; only enable/disable changes.
CREATE TABLE payment_voucher(id uuid PRIMARY KEY,code varchar(40) NOT NULL UNIQUE CHECK(code~'^[A-Z0-9][A-Z0-9_-]{3,39}$'),organization_id uuid REFERENCES organization(id),created_by uuid NOT NULL REFERENCES user_account(id),product_type varchar(20) NOT NULL CHECK(product_type IN('COURSE','RESOURCE','COMMUNITY')),product_id uuid NOT NULL,kind varchar(12) NOT NULL CHECK(kind IN('FIXED','PERCENT')),value bigint NOT NULL CHECK(value>0 AND (kind<>'PERCENT' OR value<=10000)),max_discount_vnd bigint CHECK(max_discount_vnd>0),minimum_price_vnd bigint NOT NULL CHECK(minimum_price_vnd>=0),max_uses integer NOT NULL CHECK(max_uses>0),per_learner integer NOT NULL CHECK(per_learner>0 AND per_learner<=max_uses),starts_at timestamptz NOT NULL,ends_at timestamptz NOT NULL,active boolean NOT NULL DEFAULT true,created_at timestamptz NOT NULL DEFAULT now(),CHECK(ends_at>starts_at));
CREATE TABLE voucher_redemption(id uuid PRIMARY KEY,voucher_id uuid NOT NULL REFERENCES payment_voucher(id),learner_id uuid NOT NULL REFERENCES user_account(id),order_id uuid NOT NULL UNIQUE REFERENCES payment_order(id) DEFERRABLE INITIALLY DEFERRED,base_amount_vnd bigint NOT NULL CHECK(base_amount_vnd>=5000),discount_vnd bigint NOT NULL CHECK(discount_vnd>=0 AND discount_vnd<=base_amount_vnd),code_snapshot varchar(40) NOT NULL,status varchar(16) NOT NULL DEFAULT 'RESERVED' CHECK(status IN('RESERVED','CONSUMED','RELEASED')),created_at timestamptz NOT NULL DEFAULT now(),settled_at timestamptz);
CREATE INDEX voucher_usage ON voucher_redemption(voucher_id,learner_id,status);
CREATE FUNCTION voucher_definition_immutable() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF TG_OP='DELETE' OR (to_jsonb(NEW)-'active') IS DISTINCT FROM (to_jsonb(OLD)-'active') THEN RAISE EXCEPTION 'Voucher commercial definition is immutable' USING ERRCODE='23514';END IF;RETURN NEW;END $$;
CREATE TRIGGER voucher_definition_guard BEFORE UPDATE OR DELETE ON payment_voucher FOR EACH ROW EXECUTE FUNCTION voucher_definition_immutable();
CREATE FUNCTION voucher_redemption_immutable() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF TG_OP='DELETE' OR (to_jsonb(NEW)-'status'-'settled_at') IS DISTINCT FROM (to_jsonb(OLD)-'status'-'settled_at') OR (OLD.status<>'RESERVED' AND NEW.status<>OLD.status) THEN RAISE EXCEPTION 'Voucher redemption is immutable after settlement' USING ERRCODE='23514';END IF;RETURN NEW;END $$;
CREATE TRIGGER voucher_redemption_guard BEFORE UPDATE OR DELETE ON voucher_redemption FOR EACH ROW EXECUTE FUNCTION voucher_redemption_immutable();


-- Deferred because checkout reserves the coupon before inserting its immutable order snapshot.
CREATE FUNCTION voucher_order_context_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NOT EXISTS(
  SELECT 1 FROM payment_order o JOIN payment_voucher v ON v.id=NEW.voucher_id
  WHERE o.id=NEW.order_id AND o.learner_id=NEW.learner_id
    AND o.product_type=v.product_type AND o.product_id=v.product_id
    AND o.amount_vnd=NEW.base_amount_vnd-NEW.discount_vnd
    AND (NEW.status<>'CONSUMED' OR o.status='PAID')
 ) THEN RAISE EXCEPTION 'Voucher redemption/order context mismatch' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE CONSTRAINT TRIGGER voucher_order_context AFTER INSERT OR UPDATE ON voucher_redemption
DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION voucher_order_context_guard();
