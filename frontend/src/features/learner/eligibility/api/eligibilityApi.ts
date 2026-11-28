import type { CompletionEvidence } from "@/features/learner/eligibility/types/eligibility.types"
import { apiClient } from "@/api/client/apiClient"

export const eligibilityApi = {
  evaluateCompletion: async (enrollmentId: string): Promise<CompletionEvidence> => {
    const result = await apiClient.post<Record<string, unknown>>(
      `/enrollments/${encodeURIComponent(enrollmentId)}/evaluate-completion`,
    )
    const requirements = (result.requirements ?? {}) as Record<string, unknown>
    const progress = (result.progress ?? {}) as Record<string, unknown>
    return {
      evaluationId: String(result.evaluationId ?? ""),
      enrollmentId: String(requirements.enrollment_id ?? enrollmentId),
      learnerId: "",
      courseVersionId: String(requirements.course_version_id ?? ""),
      requiredLessons: Number(requirements.required_lessons ?? 0),
      completedLessons: Number(requirements.completed_required_lessons ?? 0),
      requiredQuizzes: Number(requirements.required_quizzes ?? 0),
      passedQuizzes: Number(requirements.passed_required_quizzes ?? 0),
      requiredAssignments: Number(requirements.required_assignments ?? 0),
      passedAssignments: Number(requirements.passed_required_assignments ?? 0),
      finalAssessments: Number(requirements.final_assessments ?? 0),
      passedFinalAssessments: Number(requirements.passed_final_assessments ?? 0),
      progressPercent: Number(progress.progress_percent ?? 0),
      learningDeadlineAt: progress.learning_deadline_at == null ? null : String(progress.learning_deadline_at),
      status: String(result.status ?? "NOT_COMPLETED"),
      completed: result.status === "COMPLETED",
    }
  },
}
