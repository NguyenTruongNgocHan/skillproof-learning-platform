import { apiClient } from "@/api/client/apiClient"

export interface Readiness { ready: boolean; status: string; issues: { code: string; tab: string; targetId?: string; message: string }[] }
export interface EnrollmentRow { id: string; learnerId: string; email: string; status: string; enrolledAt: string; completedAt: string | null; retainedFreeAccess: boolean; completedResources: number; totalResources: number }
type Row = Record<string, unknown>
const text = (r: Row, ...keys: string[]) => String(keys.map((k) => r[k]).find((v) => v != null) ?? "")
const requiredCollection = (name: string): never => { throw new Error(`The current backend does not expose the ${name} read API yet.`) }

export const workspaceCourseApi = {
  async directory(organizationId: string) {
    const courses = await apiClient.get<Row[]>("/me/courses")
    const owned = courses.filter((course) => !organizationId || text(course, "organization_id", "organizationId") === organizationId)
    const result: { id: string; courseId: string; title: string; status: string }[] = []
    for (const course of owned) {
      const id = text(course, "id", "course_id")
      if (!id) continue
      const authoring = await apiClient.get<Row>(`/courses/${encodeURIComponent(id)}/authoring`)
      for (const version of (authoring.versions ?? []) as Row[]) result.push({
        id: text(version, "id"), courseId: id,
        title: text(version, "title") || text(course, "title", "slug") || "Course",
        status: text(version, "status") || text(course, "status"),
      })
    }
    return result
  },
  async readiness(versionId: string): Promise<Readiness> {
    const outline = await apiClient.get<{ items: Row[]; courseVersion: Row }>(`/course-versions/${encodeURIComponent(versionId)}/outline`)
    const items = outline.items ?? []
    const lessons = new Map<string, Row>()
    for (const row of items) if (row.lesson_id) lessons.set(String(row.lesson_id), row)
    const issues: Readiness["issues"] = []
    if (lessons.size === 0) issues.push({ code: "NO_LESSONS", tab: "curriculum", message: "Add at least one lesson before submitting this course version." })
    const emptyLessons = items.filter((row) => row.lesson_id && !row.resource_link_id && !row.lesson_quiz_id && !row.assignment_id)
    for (const row of emptyLessons) issues.push({ code: "LESSON_WITHOUT_CONTENT", tab: "curriculum", targetId: String(row.lesson_id), message: `Lesson ${text(row, "lesson_title") || row.lesson_id} needs at least one resource, quiz, or assignment.` })
    const status = text(outline.courseVersion ?? {}, "status")
    return { ready: issues.length === 0, status, issues }
  },
  enrollments: (_id: string, _query = "", _page = 0, _status = "", _start = "", _end = "") => requiredCollection("course enrollment roster"),
  enrollment: (_id: string, _enrollment: string) => requiredCollection("organizer enrollment detail"),
}

export interface EnrollmentDetail {
  enrollmentId: string; learnerId: string; email: string; status: string; enrolledAt: string; completedAt: string | null; retainedFreeAccess: boolean
  accessHistory: { id: string; type: string; source: string; cohort: string; createdAt: string; expiresAt: string | null; revokedAt: string | null }[]
  certificates: { id: string; serial: string; status: string; program: string; issuedAt: string; revokedAt: string | null; reason: string | null }[]
  completionEvidenceJson: string | null; outline: { title: string; lessons: { id: string; title: string; completed: boolean }[]; resources: { id: string; title: string; kind: string; required: boolean; completedAt: string | null }[] }[]
  assessments: { requiredOfficialAssessments: number; passedOfficialAssessments: number }
  assignments: { required: number; passed: number }
  assessmentHistory: { id: string; assessmentId: string; title: string; kind: string; required: boolean; status: string; scorePercent: number | null; passed: boolean | null; startedAt: string; deadlineAt: string; submittedAt: string | null }[]
  assignmentHistory: { id: string; title: string; required: boolean; passPercent: number; maxSubmissions: number; submissions: { id: string; status: string; scorePercent: number | null; passed: boolean | null; submittedAt: string | null; gradedAt: string | null; feedback: string | null; criterionGrades: { title: string; criterionId: string; score: number; feedback: string }[] }[] }[]
}
