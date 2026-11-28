CREATE TABLE talent_profile (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL UNIQUE REFERENCES user_account(id) ON DELETE CASCADE,
  visibility varchar(16) NOT NULL DEFAULT 'PRIVATE' CHECK(visibility IN ('PRIVATE','DISCOVERABLE','PUBLIC')), summary text, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE talent_privacy_setting (
  user_id uuid PRIMARY KEY REFERENCES user_account(id) ON DELETE CASCADE, show_courses boolean NOT NULL DEFAULT false,
  show_skills boolean NOT NULL DEFAULT false, show_certificates boolean NOT NULL DEFAULT false, show_battle boolean NOT NULL DEFAULT false,
  allow_organization_contact boolean NOT NULL DEFAULT false, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE talent_skill (
  profile_id uuid NOT NULL REFERENCES talent_profile(id) ON DELETE CASCADE, skill_id uuid NOT NULL REFERENCES skill(id) ON DELETE RESTRICT,
  proficiency varchar(20), PRIMARY KEY(profile_id,skill_id)
);
CREATE TABLE talent_experience (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), profile_id uuid NOT NULL REFERENCES talent_profile(id) ON DELETE CASCADE,
  title varchar(180) NOT NULL, organization_name varchar(180), started_on date, ended_on date, description text, CHECK(ended_on IS NULL OR started_on IS NULL OR ended_on>=started_on)
);
CREATE TABLE talent_education (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), profile_id uuid NOT NULL REFERENCES talent_profile(id) ON DELETE CASCADE,
  institution varchar(180) NOT NULL, qualification varchar(180), started_on date, ended_on date, CHECK(ended_on IS NULL OR started_on IS NULL OR ended_on>=started_on)
);
CREATE TABLE organization_learner_connection (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
  learner_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE, requested_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','DECLINED','REVOKED','BLOCKED')),
  message text, created_at timestamptz NOT NULL DEFAULT now(), decided_at timestamptz, UNIQUE(organization_id,learner_user_id)
);
CREATE TABLE research_consent (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  purpose varchar(80) NOT NULL, consent_version varchar(40) NOT NULL, granted boolean NOT NULL,
  recorded_at timestamptz NOT NULL DEFAULT now(), withdrawn_at timestamptz, UNIQUE(user_id,purpose,consent_version,recorded_at)
);
CREATE TABLE research_data_request (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), requester_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  reviewer_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, request_type varchar(20) NOT NULL CHECK(request_type IN ('EXPORT','DELETE','RESEARCH_ACCESS')),
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED','COMPLETED','CANCELLED')),
  reason text, submitted_at timestamptz NOT NULL DEFAULT now(), decided_at timestamptz
);
CREATE TABLE learning_activity_session (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), learner_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  enrollment_id uuid NOT NULL REFERENCES enrollment(id) ON DELETE CASCADE, target_type varchar(20) NOT NULL CHECK(target_type IN ('LESSON','RESOURCE','QUIZ','ASSIGNMENT','ASSESSMENT')),
  target_id uuid NOT NULL, status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','PAUSED','COMPLETED','TIMED_OUT')),
  started_at timestamptz NOT NULL DEFAULT now(), last_heartbeat_at timestamptz NOT NULL DEFAULT now(), ended_at timestamptz, credited_seconds integer NOT NULL DEFAULT 0 CHECK(credited_seconds>=0)
);
CREATE UNIQUE INDEX uq_learning_active_session ON learning_activity_session(enrollment_id) WHERE status='ACTIVE';
CREATE TABLE learning_activity_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), session_id uuid NOT NULL REFERENCES learning_activity_session(id) ON DELETE CASCADE,
  client_event_id uuid NOT NULL, event_type varchar(24) NOT NULL CHECK(event_type IN ('STARTED','HEARTBEAT','PAUSED','RESUMED','COMPLETED','TIMED_OUT')),
  occurred_at timestamptz NOT NULL DEFAULT now(), credited_seconds integer NOT NULL DEFAULT 0 CHECK(credited_seconds>=0), payload jsonb NOT NULL DEFAULT '{}', UNIQUE(session_id,client_event_id)
);
CREATE TABLE discovery_interaction (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  course_id uuid REFERENCES course(id) ON DELETE CASCADE, library_resource_id uuid REFERENCES library_resource(id) ON DELETE CASCADE,
  interaction_type varchar(24) NOT NULL CHECK(interaction_type IN ('VIEW','SAVE','SHARE','SEARCH_CLICK')), occurred_at timestamptz NOT NULL DEFAULT now(),
  CHECK(num_nonnulls(course_id,library_resource_id)=1)
);
CREATE TABLE notification (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), recipient_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  notification_type varchar(40) NOT NULL, subject_type varchar(40), subject_id uuid, payload jsonb NOT NULL DEFAULT '{}',
  created_at timestamptz NOT NULL DEFAULT now(), read_at timestamptz
);
CREATE TABLE notification_delivery (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), notification_id uuid NOT NULL REFERENCES notification(id) ON DELETE CASCADE,
  channel varchar(16) NOT NULL CHECK(channel IN ('IN_APP','EMAIL','PUSH')), status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','SENT','FAILED')),
  attempts integer NOT NULL DEFAULT 0, last_error text, attempted_at timestamptz, delivered_at timestamptz, UNIQUE(notification_id,channel)
);
CREATE TABLE outbox_event (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), event_type varchar(100) NOT NULL, aggregate_type varchar(80) NOT NULL, aggregate_id uuid NOT NULL,
  payload jsonb NOT NULL, status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','PUBLISHED','FAILED')),
  created_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz, attempts integer NOT NULL DEFAULT 0
);
