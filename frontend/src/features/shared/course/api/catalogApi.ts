import { apiClient } from "@/api/client/apiClient"
import type { PageResult } from "@/api/client/page"
import type { CatalogCourse } from "../types/catalog.types"

type CourseRow = Record<string, unknown>
const text = (row: CourseRow, ...keys: string[]) => String(keys.map((key) => row[key]).find((v) => v != null) ?? "")
const number = (row: CourseRow, ...keys: string[]) => Number(keys.map((key) => row[key]).find((v) => v != null) ?? 0)
function toCatalogCourse(row: CourseRow): CatalogCourse {
  const courseId = text(row, "course_id", "courseId", "id")
  const versionId = text(row, "id", "version_id", "versionId")
  return {
    id: courseId,
    versionId,
    versionNo: number(row, "version_no", "versionNo"),
    organizationId: text(row, "organization_id", "organizationId") || null,
    slug: text(row, "slug"),
    title: text(row, "title"),
    summary: text(row, "summary"),
    priceVnd: number(row, "price_minor", "learning_price_minor", "priceVnd"),
    certificationPriceVnd: number(row, "certification_price_minor", "certificationPriceVnd"),
    certificationProgramId: text(row, "certification_program_id") || null,
    coverMediaAssetId: text(row, "cover_media_asset_id", "coverMediaAssetId") || null,
    difficulty: text(row, "difficulty") || undefined,
    skills: Array.isArray(row.skills) ? row.skills.map(String) : [],
    enrollmentCount: number(row, "enrollment_count"),
    averageRating: row.average_rating == null ? null : number(row, "average_rating"),
    reviewCount: number(row, "review_count"),
  }
}
const enc = encodeURIComponent
export const catalogApi = {
  async search(query: string, _domain: string, _difficulty: string, page: number, _priceType = "", _sort = "NEWEST"): Promise<PageResult<CatalogCourse>> {
    const offset = page * 20
    const rows = await apiClient.get<CourseRow[]>(`/courses?${new URLSearchParams({ q: query, limit: "21", offset: String(offset) })}`)
    const hasNext = rows.length > 20
    const content = rows.slice(0, 20).map(toCatalogCourse)
    return { content, totalElements: offset + content.length, totalPages: page + 1 + (hasNext ? 1 : 0), page, size: 20, hasNext, totalKnown: false }
  },
  async list(page = 0) { return (await apiClient.get<CourseRow[]>(`/courses?${new URLSearchParams({ limit: "20", offset: String(page * 20) })}`)).map(toCatalogCourse) },
  async detail(id: string) {
    const pageSize = 100
    for (let offset = 0; ; offset += pageSize) {
      const rows = await apiClient.get<CourseRow[]>(`/courses?${new URLSearchParams({ limit: String(pageSize), offset: String(offset) })}`)
      const row = rows.find((r) => text(r, "course_id", "courseId", "id") === id)
      if (row) return toCatalogCourse(row)
      if (rows.length < pageSize) break
    }
    throw new Error("Course is not available.")
  },
  syllabus: async (versionId: string) => {
    const data = await apiClient.get<{ items: CourseRow[] }>(`/course-versions/${enc(versionId)}/outline`)
    const modules = new Map<string, { id: string; position: number; title: string; lessons: { id: string; position: number; title: string }[] }>()
    for (const row of data.items ?? []) {
      const id = text(row, "module_id")
      if (!id) continue
      const module = modules.get(id) ?? { id, position: number(row, "module_position"), title: text(row, "module_title"), lessons: [] }
      const lessonId = text(row, "lesson_id")
      if (lessonId && !module.lessons.some((lesson) => lesson.id === lessonId)) module.lessons.push({ id: lessonId, position: number(row, "lesson_position"), title: text(row, "lesson_title") })
      modules.set(id, module)
    }
    return [...modules.values()]
  },
  enroll: (courseId: string, versionId: string) => apiClient.post<{ enrollmentId: string }>(`/courses/${enc(courseId)}/versions/${enc(versionId)}/enroll`),
}
