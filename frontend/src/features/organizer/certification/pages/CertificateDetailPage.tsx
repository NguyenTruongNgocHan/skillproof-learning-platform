import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { Link, useParams } from "react-router-dom"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"

export default function CertificateDetailPage() {
  useUiLocale()
  const { id = "" } = useParams()
  return (
    <OrganizerSurface title={tr("Certificate detail")} authority="ISSUE_CERTIFICATES">
      <Link to="/organizer/certifications">{tr("Back to certifications")}</Link>
      <section className="sporg-card">
        <h2>{tr("Certificate")}</h2>
        <p>{tr("Certificate ID")}: <code>{id}</code></p>
        <p role="note">{tr("The backend provides learner certificate listing and public verification by credential ID, but no organizer certificate detail/list endpoint. Revocation is available by certificate UUID, but this screen cannot safely authorize it without a detail response linking the certificate to its course and organization.")}</p>
        <p>{tr("Use public credential verification when you have the credential ID.")}</p>
      </section>
    </OrganizerSurface>
  )
}
