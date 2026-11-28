import { useCallback } from "react"
import { t as tr, useLocale as useUiLocale, date } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import { useRemote } from "@/hooks/useRemote"
import { Empty } from "@/components/workspace/WorkspacePage"
import { RemoteState } from "@/components/ui/RemoteState"

type EnrollmentRow = { enrollment_id: string; learner_name: string; learner_email: string; status: string; enrolled_at: string; learning_deadline_at: string | null; certification_deadline_at: string | null; required_lessons: number; completed_lessons: number; assignment_submissions: number }
export function CourseEnrollmentPanel({ courseId }: { courseId: string }) {
  useUiLocale()
  const roster = useRemote(useCallback(() => apiClient.get<EnrollmentRow[]>(`/courses/${encodeURIComponent(courseId)}/enrollments?limit=100`), [courseId]))
  return <section className="sporg-card">
    <h2>{tr("Enrolled learners")}</h2>
    <p>{tr("Learner roster and progress for this course. Access is limited to the course author or members with analytics permission.")}</p>
    <RemoteState {...roster} retry={roster.reload} />
    {roster.data?.length === 0 && <Empty title={tr("No learners enrolled yet")} />}
    {roster.data && roster.data.length > 0 && <div className="sporg-table-scroll"><table className="sporg-table"><thead><tr><th>{tr("Learner")}</th><th>{tr("Status")}</th><th>{tr("Progress")}</th><th>{tr("Enrolled")}</th><th>{tr("Learning deadline")}</th><th>{tr("Certificate deadline")}</th><th>{tr("Submissions")}</th></tr></thead><tbody>{roster.data.map((row) => <tr key={row.enrollment_id}><td><strong>{row.learner_name}</strong><small>{row.learner_email}</small></td><td>{tr(row.status)}</td><td>{row.completed_lessons}/{row.required_lessons} {tr("lessons")}</td><td>{date(row.enrolled_at)}</td><td>{row.learning_deadline_at ? date(row.learning_deadline_at) : tr("No deadline")}</td><td>{row.certification_deadline_at ? date(row.certification_deadline_at) : tr("No deadline")}</td><td>{row.assignment_submissions}</td></tr>)}</tbody></table></div>}
  </section>
}
