import { Link } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useOrganizationContext } from "../../../shared/organization/providers/OrganizationProvider"
import { OrganizerSurface } from "../../../shared/organization/components/OrganizerSurface"
import { EvidenceManager } from "../../../shared/organization/components/EvidenceManager"
import Button from "@/components/ui/Button"

export default function OrganizationGovernancePage() {
  useUiLocale()
  const { organization } = useOrganizationContext()
  const organizationId = organization?.id ?? ""
  const revisionId = organization?.currentRevisionId ?? ""

  return (
    <OrganizerSurface
      title={tr("Verification & issuer")}
      description={tr(
        "Organization verification and certificate issuer authorization use separate review flows.",
      )}
      authority="MANAGE_PROFILE"
    >
      {organizationId ? (
        <EvidenceManager
          organizationId={organizationId}
          revisionId={revisionId}
          purpose="VERIFICATION"
          editable
        />
      ) : (
        <p role="status">{tr("Select an organization to manage its verification evidence.")}</p>
      )}
      <section className="sporg-card">
        <h2>{tr("Certificate issuer authorization")}</h2>
        <p>
          {tr(
            "The issuer workspace creates an application, attaches uploaded evidence, submits it for administrator review and verifies the organization wallet.",
          )}
        </p>
        <p role="note">
          {tr(
            "The current backend does not provide an organization-side API to reload issuer application status or its attached evidence after leaving that workspace.",
          )}
        </p>
        <Link to="/organizer/wallet">
          <Button>{tr("Open issuer application and wallet")}</Button>
        </Link>
      </section>
    </OrganizerSurface>
  )
}
