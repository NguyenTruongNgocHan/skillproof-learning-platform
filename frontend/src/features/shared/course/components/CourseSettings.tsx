import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useEffect, useState } from "react"
import { Link } from "react-router-dom"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import type { CourseRecord, CourseOutline } from "../types/course.types"
import { courseApi } from "../api/courseApi"
export function CourseSettings({
  course,
  outline,
  refresh,
  onDirtyChange,
}: {
  course: CourseRecord
  outline: CourseOutline
  refresh: () => void
  onDirtyChange?: (dirty: boolean) => void
}) {
  useUiLocale()

  const { can } = useOrganizationContext()
  const editable = outline.version.status === "DRAFT" && can("COURSE_EDIT", "COURSE", course.id)
  const [title, setTitle] = useState(course.title),
    [summary, setSummary] = useState(course.summary)
  const [learningDurationDays, setLearningDurationDays] = useState(outline.version.learning_duration_days?.toString() ?? "")
  const [certificationDeadlineDays, setCertificationDeadlineDays] = useState(outline.version.certification_deadline_days?.toString() ?? "")
  const [completionPercent, setCompletionPercent] = useState(outline.version.completion_min_lesson_percent ?? 100)
  const [certificateEnabled, setCertificateEnabled] = useState(outline.version.certificate_enabled ?? false)
  const { setDirty } = useOrganizationContext()
  const detailsDirty = title !== course.title || summary !== course.summary
  const policyDirty = learningDurationDays !== (outline.version.learning_duration_days?.toString() ?? "") ||
    certificationDeadlineDays !== (outline.version.certification_deadline_days?.toString() ?? "") ||
    completionPercent !== (outline.version.completion_min_lesson_percent ?? 100) ||
    certificateEnabled !== (outline.version.certificate_enabled ?? false)
  const dirty = detailsDirty || policyDirty
  const action = useAction(refresh)
  useEffect(() => {
    setDirty("course-settings", dirty)
    onDirtyChange?.(dirty)
    return () => {
      setDirty("course-settings", false)
      onDirtyChange?.(false)
    }
  }, [dirty, onDirtyChange, setDirty])
  function canSave(otherDirty: boolean) {
    return (
      !otherDirty ||
      window.confirm(
        tr("Saving reloads the saved course. Discard unsaved changes in the other settings form?"),
      )
    )
  }
  return (
    <>
      <ActionNotice {...action} />
      <div className="sporg-grid">
        <section className="sporg-card">
          <h2>{tr("Course details")}</h2>
          <form
            className="sporg-form"
            onSubmit={(event) => {
              event.preventDefault()
              if (editable && canSave(policyDirty))
                void action.run(
                  () => courseApi.policy(outline.version.id, { title: title.trim(), summary: summary.trim() }),
                  tr("Course details saved."),
                )
            }}
          >
            <Input
              label={tr("Title")}
              required
              maxLength={180}
              disabled={!editable || action.busy}
              value={title}
              onChange={(e) => setTitle(e.target.value)}
            />
            <label>
              {tr("Summary")}
              <textarea
                required
                maxLength={1000}
                disabled={!editable || action.busy}
                value={summary}
                onChange={(e) => setSummary(e.target.value)}
              />
            </label>
            {editable && (
              <Button type="submit" disabled={action.busy || !detailsDirty}>
                {tr("Save details")}
              </Button>
            )}
          </form>
        </section>
        <section className="sporg-card">
          <h2>{tr("Deadlines and completion")}</h2>
          <form
            className="sporg-form"
            onSubmit={(event) => {
              event.preventDefault()
              if (editable && canSave(detailsDirty))
                void action.run(
                    () => courseApi.policy(outline.version.id, {
                      learningDurationDays: learningDurationDays ? Number(learningDurationDays) : null,
                      certificationDeadlineDays: certificationDeadlineDays ? Number(certificationDeadlineDays) : null,
                      completionMinLessonPercent: completionPercent,
                      certificateEnabled,
                    }),
                  tr("Deadlines and completion rules saved."),
                )
            }}
          >
            <div className="sporg-fields">
              <Input label={tr("Learning deadline after enrollment (days; blank means no deadline)")} type="number" min={1} disabled={!editable || action.busy} value={learningDurationDays} onChange={(e) => setLearningDurationDays(e.target.value)} />
              <Input label={tr("Certification deadline after enrollment (days; blank means no deadline)")} type="number" min={1} disabled={!editable || action.busy} value={certificationDeadlineDays} onChange={(e) => setCertificationDeadlineDays(e.target.value)} />
              <Input label={tr("Minimum lesson completion (%)")} type="number" min={0} max={100} disabled={!editable || action.busy} value={completionPercent} onChange={(e) => setCompletionPercent(Number(e.target.value))} />
            </div>
            <label className="sporg-checkbox"><input type="checkbox" disabled={!editable || action.busy} checked={certificateEnabled} onChange={(e) => setCertificateEnabled(e.target.checked)} /> {tr("This course may issue a certificate after issuer approval")}</label>
            <p>{tr("The learning deadline can close course access. The certification deadline controls how long a learner remains eligible to earn certification. The server checks both deadlines when processing enrollment and final assessment.")}</p>
            <p>{tr("Enabling certificates here does not grant issuer permission. Organization certification programs still require admin approval before an NFT certificate can be issued.")}</p>
            {editable && (
              <Button type="submit" disabled={action.busy || !policyDirty}>
                {tr("Save completion policy")}
              </Button>
            )}
          </form>
        </section>
        <section className="sporg-card sporg-full">
          <h2>{tr("Access & pricing")}</h2>
          <p>
            {tr(
              "Initial and subsequent commercial prices are managed in the pricing workspace with MANAGE_PRICING authority. Sales availability remains separate from content publication.",
            )}
          </p>
          <Link to={`/organizer/pricing?version=${encodeURIComponent(outline.version.id)}`}>
            {tr("Open pricing for this course version")}
          </Link>
          <p>
            {tr("Version ID for your pricing manager:")}
            <code>{outline.version.id}</code>
          </p>
        </section>
      </div>
    </>
  )
}
