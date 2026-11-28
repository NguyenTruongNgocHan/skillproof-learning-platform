import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { organizationApi } from "@/features/shared/organization/api/organizationApi"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { organizerError } from "@/features/shared/organization/utils/errorMessage"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { useToast } from "@/contexts/toast"
import { useEffect, useState } from "react"
export function OrganizationProfilePanel({
  onDirtyChange,
}: { onDirtyChange?: (dirty: boolean) => void } = {}) {
  useUiLocale()

  const { organization, grants, refresh, setDirty } = useOrganizationContext()
  const [form, setForm] = useState({
    displayName: organization?.displayName ?? "",
    website: organization?.website ?? "",
    industry: organization?.industry ?? "",
    contactPhone: organization?.contactPhone ?? "",
  })
  const [dirty, markDirty] = useState(false),
    [busy, setBusy] = useState(false),
    [error, setError] = useState("")
  const { toast } = useToast()
  useEffect(() => {
    onDirtyChange?.(dirty)
    return () => onDirtyChange?.(false)
  }, [dirty, onDirtyChange])
  useEffect(() => {
    setDirty("organization-profile", dirty)
    return () => setDirty("organization-profile", false)
  }, [dirty, setDirty])
  useEffect(() => {
    if (!organization) return
    setForm({
      displayName: organization.displayName,
      website: organization.website ?? "",
      industry: organization.industry,
      contactPhone: organization.contactPhone ?? "",
    })
    markDirty(false)
    setError("")
  }, [organization])
  if (!organization) return null
  const canEdit = grants.includes("MANAGE_PROFILE")
  async function save() {
    if (
      !organization ||
      busy ||
      !grants.includes("MANAGE_PROFILE") ||
      organization.status !== "APPROVED"
    )
      return
    setBusy(true)
    setError("")
    try {
      await organizationApi.update(organization.id, form)
      markDirty(false)
      setDirty("organization-profile", false)
      await refresh()
      toast("success", tr("Organization profile saved."))
    } catch (e) {
      setError(organizerError(e, "Unable to save profile"))
    } finally {
      setBusy(false)
    }
  }
  return (
    <section className="sporg-card">
      <h2>{tr("Organization profile")}</h2>
      <dl>
        <dt>{tr("Legal name")}</dt>
        <dd>{organization.legalName}</dd>
        <dt>{tr("Country")}</dt>
        <dd>{organization.country}</dd>
        <dt>{tr("Registration number")}</dt>
        <dd>{organization.registrationNumber || tr("Not provided")}</dd>
        <dt>{tr("Verified contact")}</dt>
        <dd>
          {organization.contactName} · {organization.contactEmail}
        </dd>
        <dt>{tr("Status")}</dt>
        <dd>{organization.status}</dd>
      </dl>
      <p>
        {tr(
          "Legal identity and submitted evidence remain in the reviewed application. Update public and contact details below.",
        )}
      </p>
      {error && (
        <p role="alert" className="sporg-alert">
          {error}
        </p>
      )}
      {canEdit ? (
        <form
          className="sporg-form"
          onSubmit={(e) => {
            e.preventDefault()
            void save()
          }}
        >
          <div className="sporg-fields">
            {(Object.keys(form) as (keyof typeof form)[]).map((key) => (
              <Input
                key={key}
                label={
                  {
                    displayName: tr("Display name"),
                    website: tr("Website"),
                    industry: tr("Industry"),
                    contactPhone: tr("Contact phone"),
                  }[key]
                }
                type={key === "website" ? "url" : key === "contactPhone" ? "tel" : "text"}
                required={key === "displayName" || key === "industry"}
                maxLength={
                  {
                    displayName: 200,
                    website: 500,
                    industry: 120,
                    contactPhone: 60,
                  }[key]
                }
                disabled={busy}
                value={form[key]}
                onChange={(e) => {
                  setForm((f) => ({ ...f, [key]: e.target.value }))
                  markDirty(true)
                }}
              />
            ))}
          </div>
          <Button type="submit" disabled={busy || !dirty}>
            {busy ? tr("Saving…") : tr("Save profile")}
          </Button>
        </form>
      ) : (
        <p>
          {tr("You have read access. Ask your manager for profile management permission to edit.")}
        </p>
      )}
    </section>
  )
}
