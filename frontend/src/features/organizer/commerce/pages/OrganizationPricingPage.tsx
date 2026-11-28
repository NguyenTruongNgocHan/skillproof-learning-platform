import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useSearchParams } from "react-router-dom"
import Input from "@/components/ui/Input"
import Button from "@/components/ui/Button"
import { useCallback, useState } from "react"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { workspaceCourseApi } from "@/features/shared/course/api/workspaceCourseApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { CourseCommercialPanel } from "../../../shared/pricing/components/CourseCommercialPanel"
export default function OrganizationPricingPage() {
  useUiLocale()

  const { organization, confirmDiscard } = useOrganizationContext()
  const remote = useRemote(
    useCallback(() => workspaceCourseApi.directory(organization?.id ?? ""), [organization?.id]),
  )
  const [params] = useSearchParams()
  const [selected, setSelected] = useState(params.get("version") ?? "")
  const [lookup, setLookup] = useState(selected)
  const versionId = selected || remote.data?.[0]?.id || ""
  return (
    <OrganizerSurface
      title={tr("Pricing & promotions")}
      description={tr("Manage commercial offers independently of course authoring authority.")}
      authority="MANAGE_PRICING"
    >
      <RemoteState {...remote} retry={remote.reload} />
      {remote.data?.length === 0 && <p>{tr("No published course available for pricing.")}</p>}
      <form
        className="sporg-form"
        onSubmit={(e) => {
          e.preventDefault()
          if (confirmDiscard()) setSelected(lookup.trim())
        }}
      >
        <Input
          label={tr("Course version ID from your content author (including drafts)")}
          value={lookup}
          onChange={(e) => setLookup(e.target.value)}
          required
          pattern="[0-9a-fA-F-]{36}"
        />
        <Button type="submit" variant="outline">
          {tr("Open course pricing")}
        </Button>
      </form>
      {versionId && (
        <>
          <label>
            {tr("Published course version")}
            <select
              value={remote.data?.some((v) => v.id === versionId) ? versionId : ""}
              onChange={(e) => {
                if (confirmDiscard("Discard unsaved commercial settings?"))
                  setSelected(e.target.value)
              }}
            >
              <option value="">{tr("Explicit version selected")}</option>
              {remote.data?.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.title} · {v.id}
                </option>
              ))}
            </select>
          </label>
          <CourseCommercialPanel key={versionId} versionId={versionId} />
        </>
      )}
    </OrganizerSurface>
  )
}
