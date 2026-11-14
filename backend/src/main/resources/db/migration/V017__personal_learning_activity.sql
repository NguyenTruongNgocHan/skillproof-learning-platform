CREATE TABLE personal_activity_event (
    id uuid PRIMARY KEY,
    actor_id uuid NOT NULL REFERENCES user_account(id),
    actor_role varchar(16) NOT NULL CHECK (actor_role IN ('ADMIN','ORGANIZER','LEARNER','UNKNOWN')),
    event_type varchar(16) NOT NULL CHECK (event_type IN ('READ','ACTION')),
    http_method varchar(10) NOT NULL,
    route varchar(300) NOT NULL,
    outcome varchar(12) NOT NULL CHECK (outcome IN ('SUCCESS','FAILURE')),
    http_status integer NOT NULL CHECK (http_status BETWEEN 100 AND 599),
    occurred_at timestamptz NOT NULL
);
CREATE INDEX ix_personal_activity_actor_time
    ON personal_activity_event(actor_id, occurred_at DESC, id);
CREATE INDEX ix_personal_activity_route_time
    ON personal_activity_event(route, occurred_at DESC);

CREATE TABLE learning_activity_session (
    id uuid PRIMARY KEY,
    learner_id uuid NOT NULL REFERENCES user_account(id),
    enrollment_id uuid NOT NULL REFERENCES enrollment(id),
    course_version_id uuid NOT NULL REFERENCES course_version(id),
    lesson_id uuid REFERENCES course_lesson(id),
    resource_id uuid REFERENCES course_resource(id),
    target_type varchar(12) NOT NULL CHECK (target_type IN ('LESSON','RESOURCE')),
    target_id uuid NOT NULL,
    start_event_id uuid NOT NULL UNIQUE,
    status varchar(12) NOT NULL CHECK (status IN ('ACTIVE','PAUSED','COMPLETED','EXITED','TIMED_OUT')),
    started_at timestamptz NOT NULL,
    last_heartbeat_at timestamptz NOT NULL,
    ended_at timestamptz,
    active_seconds integer NOT NULL DEFAULT 0 CHECK (active_seconds >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((target_type = 'LESSON' AND lesson_id = target_id AND resource_id IS NULL)
        OR (target_type = 'RESOURCE' AND resource_id = target_id AND lesson_id IS NOT NULL)),
    CHECK ((status IN ('ACTIVE','PAUSED') AND ended_at IS NULL)
        OR (status IN ('COMPLETED','EXITED','TIMED_OUT') AND ended_at IS NOT NULL))
);
CREATE INDEX ix_learning_activity_learner_time
    ON learning_activity_session(learner_id, started_at DESC, id);
CREATE INDEX ix_learning_activity_enrollment
    ON learning_activity_session(enrollment_id, started_at DESC, id);
CREATE UNIQUE INDEX uq_learning_activity_one_active_per_enrollment
    ON learning_activity_session(enrollment_id) WHERE status = 'ACTIVE';

CREATE TABLE learning_activity_event (
    id uuid PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES learning_activity_session(id),
    learner_id uuid NOT NULL REFERENCES user_account(id),
    client_event_id uuid NOT NULL UNIQUE,
    event_type varchar(16) NOT NULL CHECK (event_type IN
        ('STARTED','HEARTBEAT','PAUSED','RESUMED','COMPLETED','EXITED','TIMED_OUT')),
    occurred_at timestamptz NOT NULL,
    active_seconds_delta integer NOT NULL DEFAULT 0 CHECK (active_seconds_delta BETWEEN 0 AND 60),
    event_data jsonb NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(event_data) = 'object')
);
CREATE INDEX ix_learning_activity_event_session_time
    ON learning_activity_event(session_id, occurred_at, id);
CREATE INDEX ix_learning_activity_event_learner_time
    ON learning_activity_event(learner_id, occurred_at DESC, id);
-- Learning activity is operational/personal data and may be purged by the configured retention job.
-- Security and business audit records remain append-only in their own tables.
