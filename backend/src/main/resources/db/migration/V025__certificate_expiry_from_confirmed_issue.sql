-- A pending blockchain issuance has no issued_at timestamp yet. Calculate the
-- certificate validity window when the certificate becomes ISSUED, using the
-- actual issuance timestamp rather than the earlier pending-record timestamp.
CREATE OR REPLACE FUNCTION set_certificate_expiry_from_program() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE validity integer;
BEGIN
  IF NEW.status <> 'ISSUED' OR NEW.issued_at IS NULL THEN
    RETURN NEW;
  END IF;

  SELECT validity_days INTO validity
  FROM certification_program
  WHERE id = NEW.certification_program_id;

  IF validity IS NULL THEN
    NEW.expires_at := NULL;
  ELSE
    NEW.expires_at := NEW.issued_at + make_interval(days => validity);
  END IF;
  RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_certificate_expiry_from_program ON certificate;
CREATE TRIGGER trg_certificate_expiry_from_program
  BEFORE INSERT ON certificate
  FOR EACH ROW EXECUTE FUNCTION set_certificate_expiry_from_program();

DROP TRIGGER IF EXISTS trg_certificate_expiry_after_issue ON certificate;
CREATE TRIGGER trg_certificate_expiry_after_issue
  BEFORE UPDATE OF status, issued_at ON certificate
  FOR EACH ROW EXECUTE FUNCTION set_certificate_expiry_from_program();

-- Repair certificates issued before this migration where the pending-to-issued
-- transition did not populate the expiry timestamp.
UPDATE certificate c
SET expires_at = c.issued_at + make_interval(days => cp.validity_days)
FROM certification_program cp
WHERE cp.id = c.certification_program_id
  AND c.status = 'ISSUED'
  AND c.issued_at IS NOT NULL
  AND cp.validity_days IS NOT NULL
  AND c.expires_at IS NULL;

-- Expiry is a persisted lifecycle state. Public verification also checks the
-- timestamp directly, so it remains accurate even before this worker runs.
CREATE INDEX IF NOT EXISTS ix_certificate_expiry
  ON certificate(expires_at)
  WHERE status = 'ISSUED' AND expires_at IS NOT NULL;
