-- Fresh database only. Feature: organization_resource_authority
-- Organization module: explicit actions, typed scopes, attributable grant lifecycle.
CREATE TABLE organization_permission (
  id uuid PRIMARY KEY,
  organization_id uuid NOT NULL REFERENCES organization(id),
  user_id uuid NOT NULL REFERENCES user_account(id),
  action varchar(40) NOT NULL,
  course_id uuid REFERENCES course(id),
  bank_id uuid REFERENCES question_bank(id),
  library_id uuid REFERENCES library_resource(id),
  active boolean NOT NULL DEFAULT true,
  granted_by uuid NOT NULL REFERENCES user_account(id),
  granted_at timestamptz NOT NULL DEFAULT now(),
  revoked_at timestamptz,
  CHECK(num_nonnulls(course_id, bank_id, library_id) <= 1),
  FOREIGN KEY(organization_id, user_id) REFERENCES organization_membership(organization_id, user_id)
);

CREATE UNIQUE INDEX uq_org_permission ON organization_permission(
  organization_id,
  user_id,
  action,
  coalesce(
    course_id,
    bank_id,
    library_id,
    '00000000-0000-0000-0000-000000000000' :: uuid
  )
);

CREATE FUNCTION validate_permission_scope() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.course_id IS NOT NULL
AND NOT EXISTS(
  SELECT
    1
  FROM
    course
  WHERE
    id = NEW.course_id
    AND organization_id = NEW.organization_id
) THEN RAISE EXCEPTION 'course scope mismatch';

END IF;

IF NEW.bank_id IS NOT NULL
AND NOT EXISTS(
  SELECT
    1
  FROM
    question_bank
  WHERE
    id = NEW.bank_id
    AND organization_id = NEW.organization_id
) THEN RAISE EXCEPTION 'bank scope mismatch';

END IF;

IF NEW.library_id IS NOT NULL
AND NOT EXISTS(
  SELECT
    1
  FROM
    library_resource
  WHERE
    id = NEW.library_id
    AND organization_id = NEW.organization_id
) THEN RAISE EXCEPTION 'library scope mismatch';

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER permission_scope_guard BEFORE
INSERT
  OR
UPDATE
  ON organization_permission FOR EACH ROW EXECUTE FUNCTION validate_permission_scope();

CREATE FUNCTION revoke_scoped_membership_permissions() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF OLD.active
AND NOT NEW.active THEN
UPDATE
  organization_permission
SET
  active = false,
  revoked_at = now()
WHERE
  organization_id = NEW.organization_id
  AND user_id = NEW.user_id
  AND active;

END IF;

RETURN NEW;

END $$;

CREATE TRIGGER membership_scoped_revocation
AFTER
UPDATE
  OF active ON organization_membership FOR EACH ROW EXECUTE FUNCTION revoke_scoped_membership_permissions();
