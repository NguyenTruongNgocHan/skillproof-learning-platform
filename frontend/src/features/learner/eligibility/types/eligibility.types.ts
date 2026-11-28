export interface CompletionEvidence {
  evaluationId: string
  enrollmentId: string
  learnerId: string
  courseVersionId: string
  requiredLessons: number
  completedLessons: number
  requiredQuizzes: number
  passedQuizzes: number
  requiredAssignments: number
  passedAssignments: number
  finalAssessments: number
  passedFinalAssessments: number
  progressPercent: number
  learningDeadlineAt: string | null
  status: string
  completed: boolean
}
