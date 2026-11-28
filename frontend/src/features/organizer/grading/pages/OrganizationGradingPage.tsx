import { useCallback, useMemo, useState } from "react"
import { t as tr, useLocale as useUiLocale, useT, date } from "@/locales/index"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { courseApi } from "@/features/shared/course/api/courseApi"
import { assignmentApi } from "../../../shared/assignment/api/assignmentApi"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { Empty } from "@/components/workspace/WorkspacePage"

interface QueueRow { submission_id: string; assignment_id: string; enrollment_id: string; attempt_no: number; context: string; status: string; submitted_at: string; title: string; learner_id: string }
export default function OrganizationGradingPage() {
  useUiLocale()
  const t = useT()
  const { organization } = useOrganizationContext()
  const org = organization?.id ?? ""
  const courses = useRemote(useCallback(() => org ? courseApi.list(org) : Promise.resolve([]), [org]))
  const [courseId, setCourseId] = useState("")
  const selected = useMemo(() => courses.data?.find((course) => course.id === courseId), [courses.data, courseId])
  const queue = useRemote(useCallback(() => courseId ? assignmentApi.gradingQueue(courseId) : Promise.resolve([]), [courseId]))
  const action = useAction(queue.reload)
  const queueRows = (queue.data ?? []) as unknown as QueueRow[]
  return <OrganizerSurface title={tr("Assignment grading")} description={tr("Select a course to load its course-scoped submission queue.")} authority="GRADE_ASSIGNMENTS">
    <RemoteState {...courses} retry={courses.reload} />
    <section className="sporg-card sporg-form">
      <label>{t("Course")}<select value={courseId} onChange={(event) => setCourseId(event.target.value)}><option value="">{t("Select a course")}</option>{courses.data?.map((course) => <option key={course.id} value={course.id}>{course.title}</option>)}</select></label>
    </section>
    <ActionNotice {...action} />
    {courseId && <><RemoteState {...queue} retry={queue.reload} />
      <p className="sporg-alert" role="note">{t("The backend queue currently returns submission metadata but not the learner answer or attached files. Grade actions are withheld until a submission detail endpoint is available, so no score can be recorded without reviewing the work.")}</p>
      {queueRows.length === 0 && <Empty title={t("No submitted work is waiting in this course")} />}
      {queueRows.map((row) => <article className="sporg-row" key={row.submission_id}>
        <div><strong>{row.title}</strong><small>{t("Learner ID")}: {row.learner_id} · {t("Attempt")}: {row.attempt_no} · {row.context} · {date(row.submitted_at)}</small><small>{t("Submission")}: {row.submission_id}</small></div>
        <span>{row.status}</span>
      </article>)}
      <p>{t("API gap to complete grading: GET /api/v1/assignment-submissions/{submissionId} with answer text and media attachments. Then connect the existing grade endpoint.")}</p>
    </>}
    {!selected && !courseId && <Empty title={t("Choose a course to view its grading queue")} />}
  </OrganizerSurface>
}
