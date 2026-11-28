ALTER TABLE user_account ADD COLUMN avatar_media_asset_id uuid;

CREATE TABLE media_storage_object (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), storage_provider varchar(24) NOT NULL, bucket_name varchar(120) NOT NULL,
  object_key varchar(700) NOT NULL, object_version varchar(300), checksum_sha256 char(64) NOT NULL, byte_size bigint NOT NULL CHECK(byte_size>=0),
  content_type varchar(160) NOT NULL, status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','AVAILABLE','DELETE_PENDING','DELETED','FAILED')),
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(storage_provider,bucket_name,object_key,object_version)
);
CREATE TABLE media_asset (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), storage_object_id uuid NOT NULL UNIQUE REFERENCES media_storage_object(id) ON DELETE RESTRICT,
  uploaded_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT, original_filename varchar(255) NOT NULL,
  media_type varchar(24) NOT NULL CHECK(media_type IN ('IMAGE','VIDEO','AUDIO','DOCUMENT','OTHER')), visibility varchar(16) NOT NULL DEFAULT 'PRIVATE' CHECK(visibility IN ('PRIVATE','PUBLIC')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_media_asset_uploader ON media_asset(uploaded_by_user_id,created_at DESC);
CREATE TABLE direct_upload_ticket (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), requested_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE CASCADE,
  storage_object_id uuid UNIQUE REFERENCES media_storage_object(id) ON DELETE SET NULL, object_key varchar(700) NOT NULL UNIQUE,
  expected_content_type varchar(160) NOT NULL, expected_byte_size bigint NOT NULL CHECK(expected_byte_size>0), status varchar(16) NOT NULL DEFAULT 'ISSUED' CHECK(status IN ('ISSUED','COMPLETED','EXPIRED','CANCELLED','FAILED')),
  expires_at timestamptz NOT NULL, completed_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE media_cleanup_task (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), storage_object_id uuid NOT NULL REFERENCES media_storage_object(id) ON DELETE CASCADE,
  status varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','RUNNING','DONE','FAILED','CANCELLED')), scheduled_at timestamptz NOT NULL,
  attempts integer NOT NULL DEFAULT 0 CHECK(attempts>=0), last_error text, completed_at timestamptz, UNIQUE(storage_object_id)
);
CREATE TABLE library_resource (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), created_by_user_id uuid NOT NULL REFERENCES user_account(id) ON DELETE RESTRICT,
  resource_type varchar(24) NOT NULL CHECK(resource_type IN ('COURSE','QUIZ','PDF','VIDEO','IMAGE','AUDIO','DOCUMENT','LINK','OTHER')),
  title varchar(200) NOT NULL CHECK(length(btrim(title))>0), description text, body text, source_url varchar(1200), course_version_id uuid UNIQUE, visibility varchar(16) NOT NULL DEFAULT 'PRIVATE' CHECK(visibility IN ('PRIVATE','PUBLIC')),
  status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING_REVIEW','PUBLISHED','REJECTED','WITHDRAWN')),
  review_reason text, reviewed_by_user_id uuid REFERENCES user_account(id) ON DELETE SET NULL, reviewed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE library_resource_media (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), library_resource_id uuid NOT NULL REFERENCES library_resource(id) ON DELETE CASCADE,
  media_asset_id uuid NOT NULL REFERENCES media_asset(id) ON DELETE RESTRICT, usage_type varchar(24) NOT NULL DEFAULT 'ATTACHMENT', position integer NOT NULL DEFAULT 1 CHECK(position>0),
  UNIQUE(library_resource_id,media_asset_id,usage_type), UNIQUE(library_resource_id,position)
);
CREATE TABLE organization_brand (
  organization_id uuid PRIMARY KEY REFERENCES organization(id) ON DELETE CASCADE, logo_media_asset_id uuid REFERENCES media_asset(id) ON DELETE SET NULL,
  cover_media_asset_id uuid REFERENCES media_asset(id) ON DELETE SET NULL, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE organization_revision_evidence (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(), revision_id uuid NOT NULL REFERENCES organization_revision(id) ON DELETE CASCADE,
  media_asset_id uuid NOT NULL REFERENCES media_asset(id) ON DELETE RESTRICT, evidence_type varchar(40) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(revision_id,media_asset_id,evidence_type)
);

ALTER TABLE user_account ADD CONSTRAINT fk_user_avatar_media FOREIGN KEY(avatar_media_asset_id) REFERENCES media_asset(id) ON DELETE SET NULL;
