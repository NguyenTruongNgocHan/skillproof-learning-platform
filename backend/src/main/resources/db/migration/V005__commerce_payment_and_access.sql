CREATE TABLE course_sale_policy (
  course_version_id uuid PRIMARY KEY REFERENCES course_version(id) ON DELETE CASCADE,
  access_mode varchar(16) NOT NULL CHECK(access_mode IN ('PUBLIC','RESTRICTED','INVITE_ONLY')),
  learning_price_minor bigint NOT NULL DEFAULT 0 CHECK(learning_price_minor>=0), certificate_price_minor bigint NOT NULL DEFAULT 0 CHECK(certificate_price_minor>=0),
  enrollment_open_at timestamptz, enrollment_close_at timestamptz, active boolean NOT NULL DEFAULT true,
  CHECK(enrollment_close_at IS NULL OR enrollment_open_at IS NULL OR enrollment_close_at>enrollment_open_at)
);
CREATE TABLE voucher (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), code varchar(64) NOT NULL UNIQUE, discount_type varchar(16) NOT NULL CHECK(discount_type IN ('FIXED','PERCENT')),
  discount_value bigint NOT NULL CHECK(discount_value>0), max_redemptions integer CHECK(max_redemptions IS NULL OR max_redemptions>0),
  starts_at timestamptz, ends_at timestamptz, active boolean NOT NULL DEFAULT true, created_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  CHECK(ends_at IS NULL OR starts_at IS NULL OR ends_at>starts_at), CHECK(discount_type<>'PERCENT' OR discount_value<=100)
);
CREATE TABLE payment_order (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  course_version_id uuid REFERENCES course_version(id) ON DELETE RESTRICT, order_type varchar(20) NOT NULL CONSTRAINT ck_payment_order_type CHECK(order_type IN ('COURSE_ACCESS','CERTIFICATE_FEE')),
  amount_minor bigint NOT NULL CHECK(amount_minor>=0), currency char(3) NOT NULL DEFAULT 'VND', status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','PAID','FAILED','CANCELLED','EXPIRED','REFUNDED')),
  idempotency_key varchar(128) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), expires_at timestamptz NOT NULL, paid_at timestamptz,
  UNIQUE(learner_id,idempotency_key), CONSTRAINT ck_payment_order_expiry CHECK(expires_at>created_at), CONSTRAINT ck_payment_order_single_product CHECK(course_version_id IS NOT NULL)
);
CREATE TABLE payment_transaction (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), payment_order_id uuid NOT NULL REFERENCES payment_order(id) ON DELETE RESTRICT,
  provider varchar(24) NOT NULL CHECK(provider IN ('ZALOPAY','VNPAY','MANUAL')), provider_transaction_id varchar(160), status varchar(20) NOT NULL CHECK(status IN ('INITIATED','PENDING','SUCCEEDED','FAILED','REFUNDED')),
  request_payload jsonb NOT NULL DEFAULT '{}', response_payload jsonb NOT NULL DEFAULT '{}', signature_valid boolean, created_at timestamptz NOT NULL DEFAULT now(), settled_at timestamptz,
  UNIQUE(provider,provider_transaction_id)
);
CREATE TABLE payment_callback_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), provider varchar(24) NOT NULL, provider_event_id varchar(180) NOT NULL,
  payment_transaction_id uuid REFERENCES payment_transaction(id) ON DELETE SET NULL, signature_valid boolean NOT NULL, payload jsonb NOT NULL,
  received_at timestamptz NOT NULL DEFAULT now(), processed_at timestamptz, processing_status varchar(16) NOT NULL DEFAULT 'RECEIVED' CHECK(processing_status IN ('RECEIVED','PROCESSED','REJECTED','RETRY')),
  UNIQUE(provider,provider_event_id)
);
CREATE TABLE voucher_redemption (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), voucher_id uuid NOT NULL REFERENCES voucher(id) ON DELETE RESTRICT,
  learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, payment_order_id uuid NOT NULL UNIQUE REFERENCES payment_order(id) ON DELETE RESTRICT,
  redeemed_at timestamptz NOT NULL DEFAULT now(), discount_minor bigint NOT NULL CHECK(discount_minor>=0), UNIQUE(voucher_id,learner_id,payment_order_id)
);
CREATE TABLE access_request (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  course_version_id uuid NOT NULL REFERENCES course_version(id) ON DELETE CASCADE, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
  decided_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, reason text, created_at timestamptz NOT NULL DEFAULT now(), decided_at timestamptz,
  UNIQUE(learner_id,course_version_id)
);
CREATE TABLE learner_access_invitation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), invited_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  invitee_email varchar(320) NOT NULL, course_version_id uuid REFERENCES course_version(id) ON DELETE CASCADE,
  library_resource_id uuid REFERENCES library_resource(id) ON DELETE CASCADE, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','DECLINED','REVOKED','EXPIRED')),
  token_hash varchar(128) NOT NULL UNIQUE, expires_at timestamptz NOT NULL, accepted_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_access_invitation_one_target CHECK(num_nonnulls(course_version_id,library_resource_id)=1)
);
