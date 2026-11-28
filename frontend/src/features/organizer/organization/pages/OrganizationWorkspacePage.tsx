import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { LegalReverificationPanel } from "../../../shared/organization/components/LegalReverificationPanel"
import { OrganizationBrandingPanel } from "../../../shared/organization/components/OrganizationBrandingPanel"
import { useState } from "react"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import { ApplicationHistory } from "../../../shared/organization/components/ApplicationHistory"
import { OrganizationProfilePanel } from "../../../shared/organization/components/OrganizationProfilePanel"
import { OrganizationTeamPanel } from "../../../shared/organization/components/OrganizationTeamPanel"
import { OrganizationIdentity } from "../../../shared/organization/components/OrganizationIdentity"
import { OrganizerSurface } from "../../../shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "../../../shared/organization/providers/OrganizationProvider"
export default function OrganizationWorkspacePage() {
  useUiLocale()

  const { organization, grants } = useOrganizationContext()
  const [tab, setTab] = useState("profile")
  const [panelDirty, setPanelDirty] = useState(false)
  const changeTab = (next: string) => {
    if (next === tab) return
    if (panelDirty && !window.confirm(tr("Discard unsaved changes?"))) return
    setPanelDirty(false)
    setTab(next)
  }
  const tabs = [
    "profile",
    ...(grants.includes("MANAGE_MEMBERS") ? ["team"] : []),
    ...(grants.includes("MANAGE_PROFILE") ? ["branding", "images", "documents"] : []),
    ...(grants.includes("MANAGE_PROFILE") ? ["history"] : []),
  ]
  return (
    <OrganizerSurface
      title={tr("Organization")}
      description={tr("Your verified identity, team and application records.")}
    >
      {organization && <OrganizationIdentity organization={organization} />}
      <div className="sporg-local-tabs" role="tablist" aria-label={tr("Organization settings")}>
        {tabs.map((t) => (
          <button
            role="tab"
            id={`org-tab-${t}`}
            aria-selected={tab === t}
            aria-controls="org-panel"
            key={t}
            onClick={() => changeTab(t)}
          >
            {t === "history" ? tr("Application history") : t[0].toUpperCase() + t.slice(1)}
          </button>
        ))}
      </div>
      <div role="tabpanel" id="org-panel" aria-labelledby={`org-tab-${tab}`}>
        {tab === "profile" && <LegalReverificationPanel />}
        {tab === "profile" && (
          <OrganizationProfilePanel key={organization?.id} onDirtyChange={setPanelDirty} />
        )}{" "}
        {tab === "team" && grants.includes("MANAGE_MEMBERS") && (
          <OrganizationTeamPanel key={organization?.id} onDirtyChange={setPanelDirty} />
        )}{" "}
        {tab === "branding" && organization && (
          <OrganizationBrandingPanel organizationId={organization.id} />
        )}
        {tab === "images" && organization && grants.includes("MANAGE_PROFILE") && (
          <section className="sporg-card">
            <h2>{tr("Organization images")}</h2>
            <p>
              {tr(
                "Manage organization media here. Verification images must also be attached as COMPANY_IMAGE evidence in the application before submission. Uploading here alone does not satisfy verification.",
              )}
            </p>
            <MediaPanel scope="ORGANIZATION" target={organization.id} writable evidenceType="COMPANY_IMAGE" />
          </section>
        )}
        {tab === "documents" && organization && grants.includes("MANAGE_PROFILE") && (
          <section className="sporg-card">
            <h2>{tr("Submitted documents")}</h2>
            <p>
              {tr(
                "Supporting evidence is kept with application revisions. Approved application documents are read-only.",
              )}
            </p>
            <MediaPanel scope="ORGANIZATION" target={organization.id} />
          </section>
        )}
        {tab === "history" && organization && grants.includes("MANAGE_PROFILE") && (
          <ApplicationHistory
            organizationId={organization.id}
            refreshKey={organization.updatedAt}
            documentsVisible={grants.includes("MANAGE_PROFILE")}
          />
        )}
      </div>
    </OrganizerSurface>
  )
}
