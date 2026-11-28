import { useCallback, useMemo, useState } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { workspaceCourseApi } from "@/features/shared/course/api/workspaceCourseApi"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { analyticsApi } from "../../../shared/analytics/api/analyticsApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"

export default function OrganizationAnalyticsPage() {
  useUiLocale()
  const { organization } = useOrganizationContext()
  const organizationId = organization?.id ?? ""
  const courses = useRemote(useCallback(() => workspaceCourseApi.directory(organizationId), [organizationId]))
  const availableCourses = useMemo(() => [...new Map((courses.data ?? []).map((item) => [item.courseId, item])).values()], [courses.data])
  const [courseId, setCourseId] = useState("")
  const selectedCourseId = courseId || availableCourses[0]?.courseId || ""
  const report = useRemote(useCallback(() => selectedCourseId ? analyticsApi.dashboard(selectedCourseId) : Promise.reject(new Error("Select a course to view analytics.")), [selectedCourseId]))
  const metrics = report.data ? [
    [tr("Learners"), report.data.learners], [tr("Active learners"), report.data.active_learners],
    [tr("Completed"), report.data.completed_learners], [tr("Assessment attempts"), report.data.assessment_attempts],
    [tr("Passed assessments"), report.data.passed_assessments], [tr("Assignment submissions"), report.data.assignment_submissions],
    [tr("Credited learning hours"), Math.round(report.data.credited_learning_seconds / 3600)],
    [tr("Paid orders"), report.data.paid_orders], [tr("Gross paid"), report.data.gross_paid_minor],
  ] as const : []
  return <OrganizerSurface title={tr("Course analytics")} description={tr("Enrollment, learning activity, assessment and verified payment totals for a course.")} authority="VIEW_ANALYTICS">
    <section className="sporg-card"><label>{tr("Course")}<select value={selectedCourseId} onChange={(event) => setCourseId(event.target.value)}><option value="">{tr("Select a course")}</option>{availableCourses.map((item) => <option key={item.courseId} value={item.courseId}>{item.title}</option>)}</select></label><RemoteState {...courses} retry={courses.reload} /></section>
    {selectedCourseId && <><RemoteState {...report} retry={report.reload} />{report.data && <div className="sporg-metrics">{metrics.map(([label, value]) => <section className="sporg-card" key={label}><small>{label}</small><strong>{Number(value).toLocaleString()}</strong></section>)}</div>}</>}
  </OrganizerSurface>
}
