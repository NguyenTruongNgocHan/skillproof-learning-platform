import { apiClient } from "@/api/client/apiClient"
import { catalogApi } from "@/features/shared/course/api/catalogApi"
import type { Course, Enrollment, Module, Path, Progress } from "../types/learning.types"
const e = encodeURIComponent
type Row = Record<string, unknown>
export const learningApi = {
  async discover(): Promise<Path[]> { return (await catalogApi.list()).map((c) => ({ id: c.id, organization_id: c.organizationId ?? "", slug: c.slug, title: c.title, summary: c.summary, version_id: c.versionId, version_no: c.versionNo })) },
  async detail(id: string): Promise<Path> { const c = await catalogApi.detail(id); return { id: c.id, organization_id: c.organizationId ?? "", slug: c.slug, title: c.title, summary: c.summary, version_id: c.versionId, version_no: c.versionNo } },
  enroll: (courseId: string, versionId: string) => catalogApi.enroll(courseId, versionId),
  mine: () => apiClient.get<Enrollment[]>("/me/enrollments"),
  async course(id: string): Promise<Course> {
    const data = await apiClient.get<Row>(`/me/enrollments/${e(id)}/learning-history`)
    const p = (data.progress ?? {}) as Row
    const enrollment = (data.enrollment ?? {}) as Row
    const versionId = String(enrollment.course_version_id ?? enrollment.version_id ?? "")
    const outline = versionId ? await apiClient.get<{ courseVersion: Row; items: Row[] }>(`/course-versions/${e(versionId)}/outline`) : { items: [] }
    const lessons = Array.isArray(data.lessons) ? data.lessons as Row[] : []
    const completed = new Set<string>(lessons.filter((x) => x.status === "COMPLETED").map((x) => String(x.lesson_id ?? x.id)))
    const modules = new Map<string, Module>()
    for (const row of outline.items ?? []) {
      const moduleId = String(row.module_id ?? "")
      if (!moduleId) continue
      const module = modules.get(moduleId) ?? { id: moduleId, version_id: versionId, position: Number(row.module_position ?? 0), title: String(row.module_title ?? ""), lessons: [] }
      const lessonId = row.lesson_id ? String(row.lesson_id) : ""
      if (lessonId) {
        let lesson = module.lessons.find((x) => x.id === lessonId)
        if (!lesson) { lesson = { id: lessonId, position: Number(row.lesson_position ?? 0), title: String(row.lesson_title ?? ""), body: String(row.body ?? ""), completed: completed.has(lessonId), resources: [], lessonQuizId: row.lesson_quiz_id == null ? null : String(row.lesson_quiz_id), assignmentId: row.assignment_id == null ? null : String(row.assignment_id) }; module.lessons.push(lesson) }
        if (row.resource_link_id && !lesson.resources.some((x) => x.id === String(row.resource_link_id))) lesson.resources.push({ id: String(row.resource_link_id), libraryResourceId: row.library_resource_id == null ? null : String(row.library_resource_id), module_id: moduleId, position: Number(row.resource_position ?? 0), kind: String(row.resource_type ?? "FILE") as Module["lessons"][number]["resources"][number]["kind"], title: String(row.resource_title ?? row.resource_label ?? ""), body: null, url: null, required: Boolean(row.required_for_completion) })
      }
      modules.set(moduleId, module)
    }
    const progress: Progress = { completedLessons: Number(p.completed_lessons ?? p.completedLessons ?? 0), totalLessons: Number(p.required_lessons ?? p.requiredLessons ?? 0), officialAssessments: 0, passedAssessments: 0, completed: String(p.enrollment_status ?? enrollment.status) === "COMPLETED" }
    return { enrollment: enrollment as unknown as Enrollment, modules: [...modules.values()], progress }
  },
  complete: (enrollmentId: string, lessonId: string) => apiClient.put<Progress>(`/enrollments/${e(enrollmentId)}/lessons/${e(lessonId)}/progress`, { status: "COMPLETED" }),
  completeLesson: (enrollmentId: string, lessonId: string) => apiClient.put(`/enrollments/${e(enrollmentId)}/lessons/${e(lessonId)}/progress`, { status: "COMPLETED" }),
  evaluateCompletion: (enrollmentId: string) => apiClient.post(`/enrollments/${e(enrollmentId)}/evaluate-completion`),
  history: (enrollmentId: string) => apiClient.get(`/me/enrollments/${e(enrollmentId)}/learning-history`),
}
