import { useEffect, useState } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { pricingApi } from "../api/pricingApi"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import Input from "@/components/ui/Input"
import Button from "@/components/ui/Button"

export function CourseCommercialPanel({ versionId, onDirtyChange }: { versionId: string; onDirtyChange?: (dirty: boolean) => void }) {
  useUiLocale()
  const { grants, setDirty } = useOrganizationContext()
  const [accessMode, setAccessMode] = useState<"PUBLIC" | "RESTRICTED">("PUBLIC")
  const [learningPrice, setLearningPrice] = useState(0)
  const [certificatePrice, setCertificatePrice] = useState(0)
  const [openAt, setOpenAt] = useState("")
  const [closeAt, setCloseAt] = useState("")
  const [dirty, setIsDirty] = useState(false)
  const action = useAction(() => { setIsDirty(false) })
  const canPrice = grants.includes("MANAGE_PRICING")
  const [loadError, setLoadError] = useState("")
  useEffect(() => {
    let current = true
    setLoadError("")
    pricingApi.get(versionId).then((policy) => {
      if (!current) return
      setAccessMode(policy.accessMode === "RESTRICTED" ? "RESTRICTED" : "PUBLIC")
      setLearningPrice(policy.learningPriceMinor)
      setCertificatePrice(policy.certificatePriceMinor)
      setOpenAt(policy.enrollmentOpenAt ? new Date(policy.enrollmentOpenAt).toISOString().slice(0, 16) : "")
      setCloseAt(policy.enrollmentCloseAt ? new Date(policy.enrollmentCloseAt).toISOString().slice(0, 16) : "")
      setIsDirty(false)
    }).catch((error: unknown) => { if (current) setLoadError(error instanceof Error ? error.message : tr("Unable to load sale policy.")) })
    return () => { current = false }
  }, [versionId])
  useEffect(() => { setDirty("commercial", dirty); onDirtyChange?.(dirty); return () => { setDirty("commercial", false); onDirtyChange?.(false) } }, [dirty, setDirty, onDirtyChange])
  const change = (fn: () => void) => { fn(); setIsDirty(true) }
  return <section className="sporg-card">
    <h2>{tr("Enrollment and pricing")}</h2>
    <p>{tr("Configure access mode, price and enrollment window for this course version.")}</p>
    {loadError && <p role="alert">{loadError}</p>}
    <form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(() => pricingApi.save(versionId, { accessMode, learningPriceMinor: learningPrice, certificatePriceMinor: certificatePrice, enrollmentOpenAt: openAt ? new Date(openAt).toISOString() : null, enrollmentCloseAt: closeAt ? new Date(closeAt).toISOString() : null }), tr("Sale policy saved.")) }}>
      <fieldset disabled={!canPrice || action.busy}>
        <label>{tr("Access mode")}<select value={accessMode} onChange={(event) => change(() => setAccessMode(event.target.value as "PUBLIC" | "RESTRICTED"))}><option value="PUBLIC">{tr("PUBLIC")}</option><option value="RESTRICTED">{tr("RESTRICTED")}</option></select></label>
        <div className="sporg-fields">
          <Input label={tr("Learning price (minor currency units)")} type="number" min={0} required value={learningPrice} onChange={(event) => change(() => setLearningPrice(Number(event.target.value)))} />
          <Input label={tr("Certificate price (minor currency units)")} type="number" min={0} required value={certificatePrice} onChange={(event) => change(() => setCertificatePrice(Number(event.target.value)))} />
          <Input label={tr("Enrollment opens (optional)")} type="datetime-local" value={openAt} onChange={(event) => change(() => setOpenAt(event.target.value))} />
          <Input label={tr("Enrollment closes (optional)")} type="datetime-local" min={openAt} value={closeAt} onChange={(event) => change(() => setCloseAt(event.target.value))} />
        </div>
        <ActionNotice {...action} />
        <Button type="submit" disabled={!dirty || !canPrice}>{tr("Save sale policy")}</Button>
      </fieldset>
    </form>
  </section>
}
