CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE user_account (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email varchar(320) NOT NULL,
  password_hash varchar(255),
  display_name varchar(100) NOT NULL CHECK (length(btrim(display_name)) BETWEEN 2 AND 100),
  role varchar(20) NOT NULL CHECK (role IN ('LEARNER','ORGANIZER','ADMIN')),
  status varchar(24) NOT NULL DEFAULT 'PENDING_VERIFICATION' CHECK (status IN ('PENDING_VERIFICATION','ACTIVE','DISABLED','LOCKED')),
  email_verified_at timestamptz,
  headline varchar(160), bio varchar(2000), locale varchar(16) NOT NULL DEFAULT 'vi-VN', timezone varchar(64) NOT NULL DEFAULT 'Asia/Ho_Chi_Minh',
  failed_login_count integer NOT NULL DEFAULT 0 CHECK (failed_login_count >= 0), locked_until timestamptz, last_login_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((status='PENDING_VERIFICATION' AND email_verified_at IS NULL) OR status<>'PENDING_VERIFICATION')
);
CREATE UNIQUE INDEX uq_user_email_ci ON user_account(lower(btrim(email)));
CREATE TABLE auth_session (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_account_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  user_agent varchar(500), ip_address inet, created_at timestamptz NOT NULL DEFAULT now(), last_seen_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL, revoked_at timestamptz, UNIQUE(id,user_account_id), CHECK(expires_at>created_at)
);
CREATE INDEX ix_auth_session_user ON auth_session(user_account_id);
CREATE TABLE auth_token (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_account_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  session_id uuid, token_type varchar(24) NOT NULL CHECK(token_type IN ('EMAIL_VERIFICATION','PASSWORD_RESET','REFRESH')),
  token_hash varchar(128) NOT NULL UNIQUE, family_id uuid, replaced_by_id uuid REFERENCES auth_token(id),
  created_at timestamptz NOT NULL DEFAULT now(), expires_at timestamptz NOT NULL, consumed_at timestamptz, revoked_at timestamptz,
  FOREIGN KEY(session_id,user_account_id) REFERENCES auth_session(id,user_account_id) ON DELETE CASCADE,
  CHECK(expires_at>created_at), CHECK((token_type='REFRESH')=(session_id IS NOT NULL))
);
CREATE INDEX ix_auth_token_owner_type ON auth_token(user_account_id,token_type,expires_at);
CREATE TABLE oauth_account (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_account_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  provider varchar(40) NOT NULL, provider_subject varchar(255) NOT NULL, provider_email varchar(320), created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(provider,provider_subject), UNIQUE(user_account_id,provider)
);
CREATE TABLE security_audit_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_account_id uuid REFERENCES user_account(id) ON DELETE SET NULL,
  event_type varchar(80) NOT NULL, outcome varchar(20) NOT NULL, subject varchar(320), ip_address inet, user_agent varchar(500), details jsonb NOT NULL DEFAULT '{}', occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_security_audit_user_time ON security_audit_event(user_account_id,occurred_at DESC);
CREATE TABLE learner_preferences (
  user_id uuid PRIMARY KEY REFERENCES user_account(id) ON DELETE CASCADE, career_goal varchar(160), target_role varchar(160), experience_level varchar(40), weekly_goal_minutes integer CHECK(weekly_goal_minutes IS NULL OR weekly_goal_minutes>=0),
  personalization_enabled boolean NOT NULL DEFAULT true, exploration_mode boolean NOT NULL DEFAULT true, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE learner_interest (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  label varchar(120) NOT NULL, source varchar(32) NOT NULL CHECK(source IN ('USER_SELECTED','USER_CONFIRMED_AI')), created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(user_id,label)
);

CREATE TABLE organization (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), owner_user_id uuid NOT NULL UNIQUE REFERENCES user_account(id) ON DELETE RESTRICT,
  status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING','APPROVED','REJECTED','SUSPENDED')),
  current_revision_id uuid, created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE organization_revision (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  revision_no integer NOT NULL CHECK(revision_no>0), status varchar(20) NOT NULL CHECK(status IN ('DRAFT','PENDING','APPROVED','REJECTED')),
  legal_name varchar(200) NOT NULL, display_name varchar(160) NOT NULL, website_url varchar(500), industry varchar(120), country_code char(2), registration_number varchar(100), contact_name varchar(160), contact_email varchar(320), contact_phone varchar(40),
  submitted_at timestamptz, decided_at timestamptz, reviewer_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, decision_reason text,
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(organization_id,revision_no), UNIQUE(id,organization_id),
  CHECK((status='DRAFT' AND submitted_at IS NULL) OR status<>'DRAFT'), CHECK((status IN ('APPROVED','REJECTED') AND decided_at IS NOT NULL) OR status NOT IN ('APPROVED','REJECTED'))
);
ALTER TABLE organization ADD CONSTRAINT fk_organization_current_revision FOREIGN KEY(current_revision_id, id) REFERENCES organization_revision(id,organization_id) DEFERRABLE INITIALLY DEFERRED;
CREATE TABLE organization_membership (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','SUSPENDED','LEFT')),
  joined_at timestamptz NOT NULL DEFAULT now(), UNIQUE(organization_id,user_id), UNIQUE(id,organization_id), UNIQUE(id,organization_id,user_id)
);
CREATE TABLE organization_invitation (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  invited_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, invitee_email varchar(320) NOT NULL, token_hash varchar(128) NOT NULL UNIQUE,
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','DECLINED','REVOKED','EXPIRED')),
  accepted_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, created_at timestamptz NOT NULL DEFAULT now(), expires_at timestamptz NOT NULL, responded_at timestamptz,
  CHECK(expires_at>created_at)
);
CREATE TABLE organization_authority_grant (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), membership_id uuid NOT NULL REFERENCES organization_membership(id) ON DELETE CASCADE,
  authority varchar(40) NOT NULL CHECK(authority IN ('MANAGE_PROFILE','MANAGE_MEMBERS','MANAGE_CONTENT','MANAGE_PRICING','VIEW_ANALYTICS','GRADE_COURSES','ISSUE_CERTIFICATES','MANAGE_FEEDBACK')),
  granted_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, active boolean NOT NULL DEFAULT true, granted_at timestamptz NOT NULL DEFAULT now(), revoked_at timestamptz,
  UNIQUE(membership_id,authority), CHECK((active AND revoked_at IS NULL) OR NOT active)
);
CREATE TABLE organization_course_permission (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  membership_id uuid NOT NULL REFERENCES organization_membership(id) ON DELETE CASCADE, course_id uuid NOT NULL,
  permission varchar(24) NOT NULL CHECK(permission IN ('EDIT','PUBLISH','GRADE_ASSIGNMENTS','MANAGE_PRICING','ISSUE_CERTIFICATES')),
  granted_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, active boolean NOT NULL DEFAULT true, granted_at timestamptz NOT NULL DEFAULT now(), revoked_at timestamptz,
  UNIQUE(membership_id,course_id,permission)
);

ALTER TABLE organization_course_permission ADD CONSTRAINT fk_org_course_permission_membership_org FOREIGN KEY(membership_id,organization_id) REFERENCES organization_membership(id,organization_id) ON DELETE CASCADE;
