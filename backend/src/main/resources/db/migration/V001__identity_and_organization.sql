-- Fresh database only. Feature: platform_core
-- ============================================================
-- Identity accounts, sessions and recovery
-- ============================================================
-- Fresh-database baseline only. See README.md.

CREATE TABLE user_account (
    id uuid PRIMARY KEY,
    email varchar(320) NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    display_name varchar(100) NOT NULL CHECK (length(btrim(display_name)) BETWEEN 2 AND 100),
    role varchar(32) NOT NULL CHECK (role IN ('LEARNER', 'ORGANIZER', 'ADMIN')),
    status varchar(32) NOT NULL CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'DISABLED', 'LOCKED')),
    email_verified_at timestamptz,
    failed_login_count integer NOT NULL DEFAULT 0 CHECK (failed_login_count >= 0),
    locked_until timestamptz,
    last_login_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE TABLE email_verification_token (
    id uuid PRIMARY KEY,
    user_account_id uuid NOT NULL,
    token_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz,
    invalidated_at timestamptz,
    created_at timestamptz NOT NULL,
    CONSTRAINT fk_email_verification_user FOREIGN KEY (user_account_id) REFERENCES user_account (id) ON DELETE CASCADE,
    CONSTRAINT uq_email_verification_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_email_verification_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_email_verification_expiry CHECK (expires_at > created_at)
);

CREATE TABLE user_profile (
    user_account_id uuid PRIMARY KEY REFERENCES user_account (id) ON DELETE CASCADE,
    headline varchar(160),
    bio varchar(1000),
    avatar_url varchar(500),
    locale varchar(16) NOT NULL DEFAULT 'vi-VN',
    timezone varchar(64) NOT NULL DEFAULT 'Asia/Ho_Chi_Minh',
    updated_at timestamptz NOT NULL
);

CREATE TABLE auth_session (
    id uuid PRIMARY KEY,
    user_account_id uuid NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    user_agent varchar(500),
    ip_address varchar(64),
    created_at timestamptz NOT NULL,
    last_seen_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);

CREATE TABLE refresh_token (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES auth_session (id) ON DELETE CASCADE,
    token_hash varchar(64) NOT NULL UNIQUE,
    family_id uuid NOT NULL,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    consumed_at timestamptz,
    revoked_at timestamptz,
    replaced_by_id uuid
);

CREATE TABLE oauth_account (
    id uuid PRIMARY KEY,
    user_account_id uuid NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    provider varchar(32) NOT NULL,
    provider_subject varchar(255) NOT NULL,
    provider_email varchar(320),
    created_at timestamptz NOT NULL,
    UNIQUE (provider, provider_subject)
);

CREATE TABLE security_audit_event (
    id uuid PRIMARY KEY,
    user_account_id uuid REFERENCES user_account (id) ON DELETE SET NULL,
    event_type varchar(64) NOT NULL,
    outcome varchar(16) NOT NULL,
    subject varchar(320),
    ip_address varchar(64),
    user_agent varchar(500),
    details varchar(1000),
    occurred_at timestamptz NOT NULL
);

CREATE TABLE password_reset_token (
    id uuid PRIMARY KEY,
    user_account_id uuid NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    token_hash varchar(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    consumed_at timestamptz,
    invalidated_at timestamptz,
    created_at timestamptz NOT NULL
);

CREATE TABLE learner_preferences (
    user_id uuid PRIMARY KEY REFERENCES user_account (id) ON DELETE CASCADE,
    career_goal varchar(100),
    target_role varchar(100),
    skill_level varchar(20),
    weekly_goal varchar(20),
    learning_methods varchar(500),
    personalization_enabled boolean NOT NULL DEFAULT TRUE,
    exploration_mode boolean NOT NULL DEFAULT TRUE,
    goal_text varchar(1000),
    experience_level varchar(30),
    discovery_updated_at timestamptz,
    updated_at timestamptz NOT NULL
);

CREATE TABLE learner_interest (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    label varchar(100) NOT NULL,
    source varchar(30) NOT NULL CHECK (source IN ('USER_SELECTED', 'USER_CONFIRMED_AI')),
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT uq_learner_interest_user_label UNIQUE (user_id, label)
);

CREATE INDEX ix_auth_session_user ON auth_session (user_account_id);

CREATE INDEX ix_refresh_token_family ON refresh_token (family_id);

CREATE INDEX ix_refresh_token_session ON refresh_token (session_id);

CREATE UNIQUE INDEX uq_verification_active ON email_verification_token (user_account_id) WHERE consumed_at IS NULL AND invalidated_at IS NULL;

CREATE INDEX ix_reset_user ON password_reset_token (user_account_id, created_at DESC);

CREATE INDEX ix_audit_user_time ON security_audit_event (user_account_id, occurred_at DESC);


-- ============================================================
-- Organization applications, membership and authorities
-- ============================================================
-- Fresh-database baseline only. See README.md.

CREATE TABLE organization (
    id uuid PRIMARY KEY,
    owner_user_id uuid NOT NULL REFERENCES user_account (id),
    legal_name varchar(200) NOT NULL,
    display_name varchar(200) NOT NULL,
    website varchar(500),
    industry varchar(120) NOT NULL,
    country varchar(120) NOT NULL,
    registration_number varchar(120),
    contact_name varchar(150) NOT NULL,
    contact_email varchar(320) NOT NULL,
    contact_phone varchar(60),
    status varchar(20) NOT NULL,
    current_application_revision_id uuid,
    review_reason varchar(1000),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT uq_organization_owner UNIQUE (owner_user_id),
    CONSTRAINT organization_status_check CHECK (status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED', 'NEEDS_INFORMATION'))
);

CREATE TABLE organization_review (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organization (id),
    reviewer_user_id uuid NOT NULL REFERENCES user_account (id),
    decision varchar(20) NOT NULL,
    reason varchar(1000),
    reviewed_at timestamp with time zone NOT NULL,
    CONSTRAINT organization_review_decision_check CHECK (decision IN ('APPROVED', 'REJECTED', 'NEEDS_INFORMATION'))
);

CREATE TABLE organization_membership (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organization (id),
    user_id uuid NOT NULL REFERENCES user_account (id),
    active boolean NOT NULL DEFAULT TRUE,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT uq_org_member UNIQUE (organization_id, user_id)
);

CREATE TABLE organization_authority_grant (
    id uuid PRIMARY KEY,
    membership_id uuid NOT NULL REFERENCES organization_membership (id),
    authority varchar(40) NOT NULL,
    active boolean NOT NULL DEFAULT TRUE,
    granted_by uuid NOT NULL REFERENCES user_account (id),
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT uq_org_grant UNIQUE (membership_id, authority),
    CONSTRAINT authority_allowed CHECK (authority IN ('MANAGE_PROFILE', 'MANAGE_MEMBERS', 'MANAGE_CONTENT', 'ISSUE_CERTIFICATES', 'VIEW_ANALYTICS', 'MANAGE_PRICING', 'MANAGE_FEEDBACK', 'GRADE_ASSIGNMENTS'))
);

CREATE TABLE organization_invitation (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organization (id),
    email varchar(320) NOT NULL,
    token_hash varchar(64) NOT NULL UNIQUE,
    status varchar(16) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED')),
    invited_by uuid NOT NULL REFERENCES user_account (id),
    accepted_by uuid REFERENCES user_account (id),
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    accepted_at timestamptz
);

CREATE TABLE organization_application_revision (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES organization (id),
    revision_no integer NOT NULL,
    legal_name varchar(200) NOT NULL,
    display_name varchar(200) NOT NULL,
    website varchar(500),
    industry varchar(120) NOT NULL,
    country varchar(120) NOT NULL,
    registration_number varchar(120),
    contact_name varchar(150) NOT NULL,
    contact_email varchar(320) NOT NULL,
    contact_phone varchar(60),
    document_media_ids text,
    status varchar(20) NOT NULL,
    reviewer_user_id uuid,
    review_reason varchar(1000),
    submitted_at timestamp with time zone NOT NULL,
    reviewed_at timestamp with time zone,
    CONSTRAINT uq_organization_application_revision UNIQUE (organization_id, revision_no),
    CONSTRAINT organization_application_revision_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'NEEDS_INFORMATION'))
);

ALTER TABLE organization ADD CONSTRAINT fk_org_current_revision FOREIGN KEY (current_application_revision_id) REFERENCES organization_application_revision (id);

CREATE UNIQUE INDEX uq_organization_invitation_pending ON organization_invitation (organization_id, email) WHERE status = 'PENDING';

CREATE INDEX ix_organization_invitation_email ON organization_invitation (email, status);

CREATE INDEX ix_organization_revision ON organization_application_revision (organization_id, revision_no DESC);

-- Organization application reviewer progress. DEV baseline schema; tied to immutable revisions.
CREATE TABLE organization_revision_review_check (
  revision_id uuid NOT NULL REFERENCES organization_application_revision(id) ON DELETE CASCADE,
  reviewer_user_id uuid NOT NULL REFERENCES user_account(id),
  criterion_key varchar(80) NOT NULL,
  checked boolean NOT NULL DEFAULT false,
  note varchar(1000),
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (revision_id, reviewer_user_id, criterion_key)
);
CREATE TABLE organization_revision_review_check_event (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  revision_id uuid NOT NULL REFERENCES organization_application_revision(id) ON DELETE CASCADE,
  reviewer_user_id uuid NOT NULL REFERENCES user_account(id),
  criterion_key varchar(80) NOT NULL,
  checked boolean NOT NULL,
  note varchar(1000),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_org_review_check_event_revision ON organization_revision_review_check_event (revision_id, created_at);


