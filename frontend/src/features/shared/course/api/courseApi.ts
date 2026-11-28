import { apiClient } from "@/api/client/apiClient"
import type { PageResult } from "@/api/client/page"
import type { CourseRecord, CourseVersion, CourseOutline, CourseModule, CourseResource, Lesson, ResourceInput } from "../types/course.types"
const e = encodeURIComponent
type Row = Record<string, unknown>
type MappedLesson = Lesson & { resources: CourseResource[] }
type MappedModule = Omit<CourseModule, "lessons"> & { lessons: MappedLesson[] }
const arr = <T>(value: unknown): T[] => Array.isArray(value) ? value as T[] : []
async function authoringDirectory(org: string): Promise<CourseRecord[]> {
  const rows = await apiClient.get<Row[]>("/me/courses")
  const courses = rows.filter((row) => !org || String(row.organization_id ?? "") === org)
  return Promise.all(courses.map(async (row) => {
    const id = String(row.id ?? row.course_id ?? "")
    const authoring = await apiClient.get<Row>(`/courses/${e(id)}/authoring`)
    const version = arr<Row>(authoring.versions)[0]
    return { id, slug: String(row.slug ?? ""), organization_id: row.organization_id == null ? undefined : String(row.organization_id), title: String(version?.title ?? row.slug ?? "Course"), summary: String(version?.summary ?? "") }
  }))
}
export const courseApi = {
  activeSkills: () => apiClient.get<Array<{ id: string; code: string; name: string; domain_name: string }>>("/skills"),
  versionSkills: (versionId: string) => apiClient.get<{ skills: Array<{ skill_id: string; skill_name: string; weight: number }> }>(`/course-versions/${e(versionId)}/skills`),
  replaceVersionSkills: (versionId: string, skills: Array<{ skillId: string; weight: number }>) => apiClient.put<{ skills: unknown[] }>(`/course-versions/${e(versionId)}/skills`, { skills }),
  async search(org: string, query: string, page: number): Promise<PageResult<CourseRecord>> {
    const data = await authoringDirectory(org)
    const rows = data.filter((c) => `${c.title ?? ""} ${c.slug ?? ""}`.toLowerCase().includes(query.toLowerCase()))
    return { content: rows.slice(page * 20, page * 20 + 20), totalElements: rows.length, totalPages: Math.max(1, Math.ceil(rows.length / 20)), page, size: 20 }
  },
  async list(org: string) { return authoringDirectory(org) },
  create: (org: string | null, input: { slug: string; title: string; summary: string; description?: string; coverMediaAssetId?: string | null; learningDurationDays?: number | null; certificationDeadlineDays?: number | null; completionMinLessonPercent?: number; certificateEnabled?: boolean; priceMinor?: number; currency?: string }) => apiClient.post<{ courseId: string; courseVersionId: string; status: string }>("/courses", { ...input, organizationId: org }),
  edit: (id: string, input: { title?: string; summary?: string; description?: string; slug?: string }) => apiClient.put(`/courses/${e(id)}`, input),
  async versions(id: string) { const data = await apiClient.get<Row>(`/courses/${e(id)}/authoring`); return arr<CourseVersion>(data.versions ?? data.courseVersions) },
  clone: (id: string) => apiClient.post<CourseVersion>(`/courses/${e(id)}/versions`, {}),
  async outline(versionId: string): Promise<CourseOutline> {
    const data = await apiClient.get<{ courseVersion: Row; items: Row[] }>(`/course-versions/${e(versionId)}/outline`)
    const modules = new Map<string, MappedModule>()
    for (const row of data.items ?? []) {
      const mid = String(row.module_id ?? "")
      if (!mid) continue
      const module = modules.get(mid) ?? { id: mid, version_id: versionId, position: Number(row.module_position ?? 0), title: String(row.module_title ?? ""), lessons: [], resources: [] }
      const lid = row.lesson_id ? String(row.lesson_id) : ""
      if (lid) {
        let lesson = module.lessons.find((x) => x.id === lid)
        if (!lesson) { lesson = { id: lid, moduleId: mid, position: Number(row.lesson_position ?? 0), title: String(row.lesson_title ?? ""), body: String(row.body ?? ""), resources: [], lessonQuizId: row.lesson_quiz_id == null ? null : String(row.lesson_quiz_id), assignmentId: row.assignment_id == null ? null : String(row.assignment_id) }; module.lessons.push(lesson) }
        if (row.resource_link_id) lesson.resources.push({ id: String(row.resource_link_id), lesson_id: lid, module_id: mid, position: Number(row.resource_position ?? 0), title: String(row.resource_title ?? row.resource_label ?? ""), kind: String(row.resource_type ?? "FILE") as CourseResource["kind"], body: null, url: null, required: Boolean(row.required_for_completion), preview: false, libraryResourceId: row.library_resource_id == null ? null : String(row.library_resource_id) })
      }
      modules.set(mid, module)
    }
    return { version: data.courseVersion as unknown as CourseVersion, modules: [...modules.values()], offer: { accessMode: String(data.courseVersion.access_mode ?? "PUBLIC"), priceVnd: Number(data.courseVersion.price_minor ?? 0), certificationPriceVnd: Number(data.courseVersion.certification_price_minor ?? 0) }, policy: { require_all_resources: false, require_official_assessments: false } }
  },
  module: (id: string, input: { position: number; title: string; description?: string }) => apiClient.post(`/course-versions/${e(id)}/modules`, input),
  editModule: (id: string, input: { position: number; title: string; description?: string }) => apiClient.put(`/course-modules/${e(id)}`, input),
  deleteModule: (id: string) => apiClient.delete(`/course-modules/${e(id)}`),
  lesson: (id: string, input: { position: number; title: string; body: string; requiredForCompletion?: boolean; libraryResourceId?: string | null; resourceLabel?: string; initialQuiz?: object; initialAssignment?: object }) => apiClient.post<Lesson>(`/course-modules/${e(id)}/lessons`, input),
  editLesson: (id: string, input: { position: number; title: string; body: string; requiredForCompletion?: boolean }) => apiClient.put<Lesson>(`/course-lessons/${e(id)}`, input),
  deleteLesson: (id: string) => apiClient.delete(`/course-lessons/${e(id)}`),
  resource: (id: string, input: ResourceInput & { libraryResourceId?: string; resourceLabel?: string; requiredForCompletion?: boolean }) => apiClient.post(`/course-lessons/${e(id)}/resources`, input),
  editResource: (id: string, input: ResourceInput & { libraryResourceId?: string; resourceLabel?: string; requiredForCompletion?: boolean }) => apiClient.put(`/course-lesson-resources/${e(id)}`, input),
  deleteResource: (id: string) => apiClient.delete(`/course-lesson-resources/${e(id)}`),
  orderModules: (id: string, moduleIds: string[]) => apiClient.put(`/course-versions/${e(id)}/module-order`, { moduleIds }),
  orderLessons: (id: string, lessonIds: string[]) => apiClient.put(`/course-modules/${e(id)}/lesson-order`, { lessonIds }),
  orderResources: (id: string, resourceLinkIds: string[]) => apiClient.put(`/course-lessons/${e(id)}/resource-order`, { resourceLinkIds }),
  policy: (id: string, input: Record<string, unknown>) => apiClient.put(`/course-versions/${e(id)}`, input),
  offer: (id: string, input: Record<string, unknown>) => apiClient.put(`/course-versions/${e(id)}`, input),
  publish: (id: string) => apiClient.post(`/course-versions/${e(id)}/submit-review`),
  submitReview: (id: string) => apiClient.post(`/course-versions/${e(id)}/submit-review`),
}
