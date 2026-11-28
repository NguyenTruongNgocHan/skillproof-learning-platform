import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { Image, ShieldCheck } from "lucide-react"
import type { Organization } from "../types/organization.types"

export function OrganizationIdentity({ organization, logoUrl, coverUrl }: {
  organization: Pick<Organization, "id" | "displayName" | "industry" | "country" | "website" | "status">
  logoUrl?: string
  coverUrl?: string
}) {
  useUiLocale()
  const initials = organization.displayName.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join("").toUpperCase()
  return (
    <section className="sporg-identity">
      <div className="sporg-identity-cover">
        {coverUrl ? <img src={coverUrl} alt="" /> : <div className="sporg-cover-label"><Image size={18} /><span>{tr("Organization cover image is not available from the current backend.")}</span></div>}
      </div>
      <div className="sporg-identity-content">
        <div className="sporg-org-avatar">{logoUrl ? <img src={logoUrl} alt={`${organization.displayName} logo`} /> : <span aria-label={tr("Organization initials")}>{initials}</span>}</div>
        <div><h2>{organization.displayName}</h2><p>{organization.industry} · {organization.country}</p>{organization.website && /^https?:\/\//i.test(organization.website) && <a href={organization.website} target="_blank" rel="noreferrer">{tr("Visit website ↗")}</a>}</div>
        <span className={`sporg-badge sporg-badge-${organization.status.toLowerCase()}`}>{organization.status === "APPROVED" && <ShieldCheck size={14} />} {organization.status.toLowerCase()}</span>
      </div>
      <p className="sporg-muted">{tr("Public organization profile and branding read APIs are not available yet; this view uses organization data already provided by the authenticated workspace.")}</p>
    </section>
  )
}
