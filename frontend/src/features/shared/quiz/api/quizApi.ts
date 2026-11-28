import type { Assessment, AssessmentAssignment, AssessmentQuestion, AttemptView, Bank, QuestionDetail, Kind, Question, Result } from "@/features/shared/quiz/types/quiz.types"
import { apiClient } from "@/api/client/apiClient"
const enc = encodeURIComponent
type Row = Record<string, unknown>
const globalBank: Bank = { id: "global-question-pool", title: "Question pool chung" }
const unsupported = (feature: string): never => { throw new Error(`${feature} chưa có API đọc trong backend hiện tại.`) }
export const quizApi = {
  reopen: async (_id: string): Promise<Assessment> => unsupported("A published assessment is immutable; create a new course version to change it"),
  owner: async (_id: string, _input: { scope: "COURSE" | "MODULE" | "LESSON"; ownerId: string; required: boolean }) => unsupported("Assessment owner links are not part of the current schema"),
  banks: async (_org?: string): Promise<Bank[]> => [globalBank],
  createBank: async (_org: string, _title: string): Promise<Bank> => globalBank,
  async questions(_bank?: string): Promise<Question[]> {
    const rows = await apiClient.get<Row[]>(`/questions?limit=100`)
    return rows.map((row) => ({ id: String(row.question_id ?? row.id), version_id: String(row.question_version_id ?? row.version_id ?? row.id), version_no: Number(row.version_no ?? 1), stem: String(row.stem ?? "") }))
  },
  question: (id: string): Promise<QuestionDetail> => apiClient.get<QuestionDetail>(`/questions/${enc(id)}`),
  versions: (id: string): Promise<Array<{ id: string; questionId: string; versionNo: number; stem: string; createdAt: string; status: string }>> =>
    apiClient.get<Row[]>(`/questions/${enc(id)}/versions`).then((rows) => rows.map((row) => ({
      id: String(row.id), questionId: String(row.question_id), versionNo: Number(row.version_no),
      stem: String(row.stem ?? ""), createdAt: String(row.created_at ?? ""), status: String(row.status ?? ""),
    }))),
  addQuestion: async (_bank: string, data: { skillId: string; difficulty: number; stem: string; options: { body: string; correct: boolean }[]; explanation?: string }) => {
    const difficulty = (["VERY_EASY", "EASY", "MEDIUM", "HARD", "VERY_HARD"] as const)[Math.min(4, Math.max(0, Math.floor(data.difficulty) - 1))]
    return apiClient.post<{ contributionId: string; status: string }>("/question-contributions", { sourceType: "DIRECT", visibility: "PRIVATE", skillIds: [data.skillId], difficulty, stem: data.stem, options: data.options.map(({ body, correct }) => ({ body, isCorrect: correct })), explanation: data.explanation ?? "" })
  },
  reviseQuestion: (id: string, data: { skillId: string; difficulty: number; stem: string; options: { body: string; correct: boolean }[] }) => apiClient.post<{ contributionId: string; status: string }>(`/questions/${enc(id)}/revisions`, {
    skillIds: [data.skillId],
    difficulty: (["VERY_EASY", "EASY", "MEDIUM", "HARD", "VERY_HARD"] as const)[Math.min(4, Math.max(0, Math.floor(data.difficulty) - 1))],
    stem: data.stem,
    options: data.options.map(({ body, correct }) => ({ body, isCorrect: correct })),
  }),
  async assessments(version: string): Promise<Assessment[]> {
    const rows = await apiClient.get<Row[]>(`/course-versions/${enc(version)}/assessments`)
    return rows.map((row) => ({
      id: String(row.id), version_id: String(row.course_version_id), title: String(row.title),
      status: String(row.status) as Assessment["status"],
      pass_percent: Number(row.pass_percent), max_attempts: row.max_attempts == null ? null : Number(row.max_attempts),
      requires_lesson_percent: Number(row.requires_lesson_percent), question_count: Number(row.question_count ?? 0),
      assignment_count: Number(row.assignment_count ?? 0), kind: Number(row.assignment_count ?? 0) > 0 ? "ASSIGNMENT" : "QUIZ",
    }))
  },
  createAssessment: (version: string, data: { kind?: Kind; title: string; durationSeconds?: number; passPercent: number; maxAttempts: number | null; requiresLessonPercent?: number }) => apiClient.post<{ id: string }>(`/course-versions/${enc(version)}/assessments`, { title: data.title, passPercent: data.passPercent, maxAttempts: data.maxAttempts, requiresLessonPercent: data.requiresLessonPercent }),
  editAssessment: (id: string, data: { title: string; passPercent: number; maxAttempts: number | null; requiresLessonPercent: number }) => apiClient.put(`/assessments/${enc(id)}`, data),
  async assessmentQuestions(id: string): Promise<AssessmentQuestion[]> {
    const rows = await apiClient.get<Row[]>(`/assessments/${enc(id)}/questions`)
    return rows.map((row) => ({ question_version_id: String(row.question_version_id), stem: String(row.stem ?? ""), position: Number(row.position), points: Number(row.points) }))
  },
  async assignments(version: string): Promise<Array<{ id: string; title: string; lesson_id: string | null }>> {
    const rows = await apiClient.get<Row[]>(`/course-versions/${enc(version)}/assignments`)
    return rows.map((row) => ({ id: String(row.id), title: String(row.title), lesson_id: row.lesson_id == null ? null : String(row.lesson_id) }))
  },
  async assessmentAssignments(id: string): Promise<AssessmentAssignment[]> {
    const rows = await apiClient.get<Row[]>(`/assessments/${enc(id)}/assignments`)
    return rows.map((row) => ({ assignment_id: String(row.assignment_id), title: String(row.title), position: Number(row.position), lesson_id: row.lesson_id == null ? null : String(row.lesson_id) }))
  },
  attach: (assessment: string, questionVersionId: string, position: number, points: number) => apiClient.post<void>(`/assessments/${enc(assessment)}/questions`, { questionVersionId, position, points }),
  attachAssignment: (assessment: string, assignmentId: string, position: number) => apiClient.post(`/assessments/${enc(assessment)}/assignments`, { assignmentId, position }),
  detach: (assessment: string, questionVersion: string) => apiClient.delete(`/assessments/${enc(assessment)}/questions/${enc(questionVersion)}`),
  deleteAssessment: (id: string) => apiClient.delete(`/assessments/${enc(id)}`),
  publish: (id: string) => apiClient.post<Assessment>(`/assessments/${enc(id)}/publish`),
  async available(enrollment: string): Promise<Assessment[]> {
    const rows = await apiClient.get<Row[]>(`/enrollments/${enc(enrollment)}/available-assessments`)
    return rows.map((row) => ({ id: String(row.id), version_id: String(row.course_version_id), title: String(row.title), status: "PUBLISHED", kind: Number(row.assignment_count ?? 0) > 0 ? "ASSIGNMENT" : "QUIZ", pass_percent: Number(row.pass_percent), max_attempts: row.max_attempts == null ? null : Number(row.max_attempts), requires_lesson_percent: Number(row.requires_lesson_percent), question_count: Number(row.question_count ?? 0), assignment_count: Number(row.assignment_count ?? 0) }))
  },
  history: (enrollment: string) => apiClient.get<Row[]>(`/me/enrollments/${enc(enrollment)}/assessment-attempts`),
  lessonQuizHistory: (enrollment: string) => apiClient.get<Row[]>(`/me/enrollments/${enc(enrollment)}/lesson-quiz-attempts`),
  start: (assessment: string, enrollmentId: string) => apiClient.post<{ attemptId: string }>(`/assessments/${enc(assessment)}/enrollments/${enc(enrollmentId)}/attempts`),
  resume: (attempt: string): Promise<AttemptView> => apiClient.get<AttemptView>(`/assessment-attempts/${enc(attempt)}`),
  answer: (attempt: string, questionVersionId: string, optionIds: string[]) => apiClient.post<{ saved: boolean }>(`/assessment-attempts/${enc(attempt)}/answers`, { questionVersionId, selectedOptionIds: optionIds }),
  submitWritten: (attempt: string, assignmentId: string, answerText: string | null, mediaAssetIds: string[]) => apiClient.post<{ submissionId: string }>(`/assessment-attempts/${enc(attempt)}/assignments/${enc(assignmentId)}/submission`, { answerText, mediaAssetIds }),
  async submit(attempt: string): Promise<Result> { await apiClient.post(`/assessment-attempts/${enc(attempt)}/submit`); return quizApi.result(attempt) },
  result: (attempt: string): Promise<Result> => apiClient.get<Result>(`/assessment-attempts/${enc(attempt)}/result`),
}
