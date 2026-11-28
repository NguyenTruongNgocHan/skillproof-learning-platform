ALTER TABLE certificate DROP CONSTRAINT IF EXISTS certificate_status_check;
ALTER TABLE certificate ALTER COLUMN status SET DEFAULT 'PENDING';
ALTER TABLE certificate ALTER COLUMN issued_at DROP NOT NULL;
ALTER TABLE certificate ALTER COLUMN issued_at DROP DEFAULT;
ALTER TABLE certificate ADD CONSTRAINT ck_certificate_status
  CHECK(status IN('PENDING','ISSUED','REVOKED','EXPIRED'));
