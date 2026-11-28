import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { ApplicationHistory } from "@/features/shared/organization/components/ApplicationHistory"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import "@/features/shared/organization/styles/organizer.css"
import BrandLogo from "@/components/ui/BrandLogo"
import Button from "@/components/ui/Button"
import ThemeSwitcher from "@/components/ui/ThemeSwitcher"
import { useState } from "react"
import { Link, Navigate } from "react-router-dom"
export default function OrganizerVerificationPendingPage() {
  useUiLocale()

  const { owned, organization, loading, error, refresh } = useOrganizationContext()
  const { logout } = useAuth()
  const [signingOut, setSigningOut] = useState(false)
  const [actionError, setActionError] = useState("")
  async function signOut() {
    if (signingOut) return
    setSigningOut(true)
    setActionError("")
    try {
      await logout()
    } catch (cause) {
      setActionError(cause instanceof Error ? cause.message : "Unable to sign out. Please retry.")
    } finally {
      setSigningOut(false)
    }
  }
  if (loading)
    return (
      <main className="sporg" role="status">
        {tr("Checking your application…")}
      </main>
    )
  if (error)
    return (
      <main className="sporg">
        <p role="alert">{error}</p>
        <Button onClick={() => void refresh()}>{tr("Retry")}</Button>
      </main>
    )
  if (owned?.status === "APPROVED") return <Navigate to="/organizer" replace />
  if (!owned || owned.status === "DRAFT") return <Navigate to="/onboarding/organizer" replace />
  return (
    <div className="sporg-shell">
      <header className="sporg-shell-header">
        <BrandLogo />
        <ThemeSwitcher compact />
      </header>
      <main className="sporg">
        <header className="sporg-heading">
          <p className="sporg-eyebrow">{owned.status}</p>
          <h1>
            {owned.status === "SUSPENDED"
              ? tr("Your organization has been suspended")
              : ["REJECTED", "NEEDS_INFORMATION"].includes(owned.status)
                ? tr("Your application needs changes")
                : tr("Your application is under review")}
          </h1>
          <p>
            {owned.reviewReason ??
              tr("An administrator will review your submitted information and documents.")}
          </p>
        </header>
        {actionError && (
          <p className="sporg-alert" role="alert">
            {actionError}
          </p>
        )}
        <div className="sporg-actions">
          {["REJECTED", "NEEDS_INFORMATION"].includes(owned.status) && (
            <Button asChild>
              <Link to="/onboarding/organizer">{tr("Prepare another submission")}</Link>
            </Button>
          )}
          {organization && (
            <Button asChild variant="outline">
              <Link to="/organizer">{tr("Open approved workspace")}</Link>
            </Button>
          )}
          <Button variant="outline" onClick={() => void refresh()}>
            {tr("Check status")}
          </Button>
          <Button variant="ghost" disabled={signingOut} onClick={() => void signOut()}>
            {signingOut ? tr("Signing out…") : tr("Sign out")}
          </Button>
        </div>
        <section className="sporg-card">
          <h2>{tr("Submitted organization")}</h2>
          <dl>
            <dt>{tr("Legal name")}</dt>
            <dd>{owned.legalName}</dd>
            <dt>{tr("Public name")}</dt>
            <dd>{owned.displayName}</dd>
            <dt>{tr("Contact")}</dt>
            <dd>
              {owned.contactName} · {owned.contactEmail}
            </dd>
            <dt>{tr("Industry / country")}</dt>
            <dd>
              {owned.industry} / {owned.country}
            </dd>
          </dl>
        </section>
        <ApplicationHistory organizationId={owned.id} refreshKey={owned.updatedAt} />
      </main>
    </div>
  )
}
