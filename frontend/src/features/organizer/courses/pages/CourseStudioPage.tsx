import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { CourseDetailsPanel } from "../../../shared/course/components/CourseDetailsPanel"
import { t as translate } from "@/locales/index"
import { CourseMetadataPanel } from "../../../shared/course/components/CourseMetadataPanel"
import { CourseVersionComparison } from "../../../shared/course/components/CourseVersionComparison"
import { CourseArtworkPanel } from "../../../shared/course/components/CourseArtworkPanel"
import { CoursePreview } from "../../../shared/course/components/CoursePreview"
import { CourseReadinessPanel } from "../../../shared/course/components/CourseReadinessPanel"
import { CourseEnrollmentPanel } from "../../../shared/course/components/CourseEnrollmentPanel"
import { CourseCommercialPanel } from "@/features/shared/pricing/components/CourseCommercialPanel"
import { useState, useCallback, useEffect } from "react"
import { Link, useParams } from "react-router-dom"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { useAction, useRemote } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import { workspaceCourseApi } from "../../../shared/course/api/workspaceCourseApi"
import { courseApi } from "../../../shared/course/api/courseApi"
import { useCourseStudio } from "../../../shared/course/hooks/useCourseStudio"
import { CourseOutlineEditor } from "../../../shared/course/components/CourseOutlineEditor"
import { CourseSettings } from "../../../shared/course/components/CourseSettings"
import { CourseAssessments } from "@/features/shared/quiz/components/CourseAssessments"
import { CourseAssignments } from "@/features/shared/assignment/components/CourseAssignments"
export default function CourseStudioPage() {
  useUiLocale()

  const { id = "" } = useParams()
  const { organization, grants, confirmDiscard, can } = useOrganizationContext()
  const studio = useCourseStudio(id, organization?.id ?? "")
  const [tab, setTab] = useState("outline")
  const [, setSettingsDirty] = useState(false)
  const canLeave = () => {
    const ok = confirmDiscard("Discard unsaved course form changes before switching?")
    if (ok) setSettingsDirty(false)
    return ok
  }
  const [target, setTarget] = useState<string | null>(null)
  const readiness = useRemote(
    useCallback(
      () =>
        studio.versionId && studio.outline.data
          ? workspaceCourseApi.readiness(studio.versionId)
          : Promise.resolve(null),
      [studio.versionId, studio.outline.data],
    ),
  )
  useEffect(() => {
    if (!target) return
    const timer = setTimeout(() => {
      document
        .getElementById(`lesson-${target}`)
        ?.scrollIntoView({ behavior: "smooth", block: "center" })
      document
        .getElementById(`resource-${target}`)
        ?.scrollIntoView({ behavior: "smooth", block: "center" })
      setTarget(null)
    }, 80)
    return () => clearTimeout(timer)
  }, [target, tab])
  const action = useAction(studio.reload)
  const value = studio.outline.data
  const draft = value?.version.status === "DRAFT"
  const editable = Boolean(draft && can("COURSE_EDIT", "COURSE", id))
  const owners = value
    ? [
        {
          scope: "COURSE" as const,
          id: studio.versionId,
          label: tr("Entire course"),
        },
        ...value.modules.flatMap((m) => [
          { scope: "MODULE" as const, id: m.id, label: m.title },
          ...m.lessons.map((l) => ({
            scope: "LESSON" as const,
            id: l.id,
            label: `${m.title} / ${l.title}`,
          })),
        ]),
      ]
    : []
  return (
    <OrganizerSurface
      title={studio.header.data?.course.title ?? tr("Course studio")}
      description={tr("Build the outline, assessments and completion rules for this course.")}
      authority="MANAGE_CONTENT"
    >
      <div data-course-studio />
      <Link className="sporg-back" to="/organizer/courses">
        {tr("← All courses")}
      </Link>
      <RemoteState
        loading={studio.header.loading}
        error={studio.header.error}
        retry={studio.header.reload}
      />
      <ActionNotice {...action} />
      {studio.header.data && (
        <div className="sporg-toolbar">
          <label>
            {tr("Version")}
            <select
              value={studio.versionId}
              disabled={action.busy}
              onChange={(e) => {
                if (canLeave()) studio.selectVersion(e.target.value)
              }}
            >
              {studio.header.data.versions.map((v) => (
                <option key={v.id} value={v.id}>
                  {tr("v")}
                  {v.version_no} · {v.status.toLowerCase()}
                </option>
              ))}
            </select>
          </label>
          <div className="sporg-actions">
            {can("COURSE_EDIT", "COURSE", id) &&
              !studio.header.data.versions.some((v) => v.status === "DRAFT") && (
                <Button
                  disabled={action.busy}
                  variant="outline"
                  onClick={() =>
                    void action.run(() => courseApi.clone(id), tr("New draft created."))
                  }
                >
                  {tr("Create next draft")}
                </Button>
              )}
            {editable && (
              <Button
                disabled={action.busy || studio.outline.loading}
                onClick={() => {
                  if (canLeave()) setTab("publish")
                }}
              >
                {tr("Review & publish")}
              </Button>
            )}
          </div>
        </div>
      )}
      {studio.header.data && (
        <div className="sporg-toolbar">
          <strong>{draft ? tr("Draft editor") : tr("Published / archived view")}</strong>
          <div className="sporg-actions">
            <Button
              variant="outline"
              onClick={() => {
                if (canLeave()) setTab("preview")
              }}
            >
              {draft ? tr("Preview saved draft") : tr("View this published version")}
            </Button>
            <Button
              variant="outline"
              disabled={!studio.header.data.versions.some((v) => v.status === "PUBLISHED")}
              onClick={() => {
                if (canLeave()) {
                  studio.selectVersion(
                    studio.header.data!.versions.find((v) => v.status === "PUBLISHED")!.id,
                  )
                  setTab("preview")
                }
              }}
            >
              {tr("View latest publish")}
            </Button>
            <Button
              variant="outline"
              disabled={!studio.header.data.versions.some((v) => v.status === "DRAFT")}
              onClick={() => {
                if (canLeave()) {
                  studio.selectVersion(
                    studio.header.data!.versions.find((v) => v.status === "DRAFT")!.id,
                  )
                  setTab("outline")
                }
              }}
            >
              {tr("Edit draft")}
            </Button>
          </div>
        </div>
      )}
      <div className="sporg-local-tabs" role="tablist" aria-label={tr("Course studio")}>
        {[
          "details",
          "outline",
          "assessments",
          "assignments",
          "settings",
          "preview",
          "pricing",
          "learners",
          "compare",
          "publish",
        ]
          .filter((t) => t !== "pricing" || grants.includes("MANAGE_PRICING"))
          .map((t) => (
            <button
              key={t}
              role="tab"
              id={`studio-tab-${t}`}
              aria-selected={tab === t}
              aria-controls="studio-panel"
              onClick={() => {
                if (t === tab || canLeave()) setTab(t)
              }}
            >
              {translate(t)}
            </button>
          ))}
      </div>
      <RemoteState
        loading={Boolean(studio.versionId) && studio.outline.loading}
        error={studio.outline.error}
        retry={studio.outline.reload}
      />
      {value && (
        <div
          id="studio-panel"
          role="tabpanel"
          aria-labelledby={`studio-tab-${tab}`}
          key={studio.versionId}
        >
          {!draft && (
            <p className="sporg-success">
              {tr("This version is")}
              {value.version.status.toLowerCase()}
              {". Content is read-only."}
            </p>
          )}
          <div className="sporg-studio-layout">
            <aside className="sporg-outline-nav">
              <h3>{tr("Course outline")}</h3>
              {value.modules.length === 0 ? (
                <p>{tr("Add your first module in Structure.")}</p>
              ) : (
                value.modules.map((m) => (
                  <section key={m.id}>
                    <strong>
                      {m.position}. {m.title}
                    </strong>
                    {m.lessons.map((l) => (
                      <button
                        className="sporg-outline-link"
                        key={l.id}
                        onClick={() => {
                          if (canLeave()) {
                            setTab("outline")
                            setTarget(l.id)
                          }
                        }}
                      >
                        {l.position}. {l.title}
                      </button>
                    ))}
                  </section>
                ))
              )}
            </aside>
            <div>
              {tab === "details" && <CourseDetailsPanel versionId={studio.versionId} />}
              {tab === "outline" && (
                <CourseOutlineEditor outline={value} refresh={studio.outline.reload} />
              )}
              {tab === "assessments" && (
                <CourseAssessments
                  versionId={studio.versionId}
                  owners={owners}
                  editable={editable}
                  onChanged={readiness.reload}
                />
              )}
              {tab === "assignments" && (
                <CourseAssignments
                  courseId={id}
                  versionId={studio.versionId}
                  owners={owners}
                  editable={editable}
                  onChanged={readiness.reload}
                />
              )}
              {tab === "compare" && (
                <CourseVersionComparison
                  versions={studio.header.data!.versions}
                  current={studio.versionId}
                />
              )}
              {tab === "preview" && (
                <CoursePreview course={studio.header.data!.course} outline={value} />
              )}
              {tab === "pricing" && grants.includes("MANAGE_PRICING") && (
                <CourseCommercialPanel
                  versionId={studio.versionId}
                  onDirtyChange={setSettingsDirty}
                />
              )}
              {tab === "learners" && <CourseEnrollmentPanel courseId={studio.header.data!.course.id} />}
              {tab === "publish" && (
                <CourseReadinessPanel
                  versionId={studio.versionId}
                  navigate={(next, id) => {
                    if (canLeave()) {
                      setTab(next)
                      setTarget(id ?? null)
                    }
                  }}
                  published={studio.reload}
                  canPublish={can("COURSE_PUBLISH", "COURSE", id)}
                />
              )}
              {tab === "settings" && (
                <>
                  {editable && <CourseArtworkPanel versionId={studio.versionId} />}
                  <CourseMetadataPanel
                    versionId={studio.versionId}
                    editable={editable}
                    onChanged={readiness.reload}
                  />
                  <CourseSettings
                    course={studio.header.data!.course}
                    outline={value}
                    refresh={studio.reload}
                    onDirtyChange={setSettingsDirty}
                  />
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </OrganizerSurface>
  )
}
