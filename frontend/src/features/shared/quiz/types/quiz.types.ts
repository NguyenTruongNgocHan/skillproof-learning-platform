export type Kind = "PRACTICE" | "MOCK" | "OFFICIAL"

export interface Bank {
  id: string
  organization_id?: string
  organizationId?: string
  archived?: boolean
  title: string
}

export interface Question {
  archived?: boolean
  id: string
  version_id: string
  version_no: number
  stem: string
}

export interface QuestionDetail {
  question: { id: string; bank_id: string; bank_owner: string }
  version: { id: string; question_id: string; version_no: number; stem: string; explanation?: string | null; difficulty: string; created_at: string }
  options: Choice[]
  skills: { skill_id: string; code: string; name: string; weight: number }[]
}

export interface Choice {
  id: string
  body: string
  position: number
  correct?: boolean
}

export interface Assessment {
  ownerScope?: "COURSE" | "MODULE" | "LESSON"
  ownerId?: string
  required?: boolean
  id: string
  version_id: string
  kind: "QUIZ" | "ASSIGNMENT"
  title: string
  status: "DRAFT" | "PUBLISHED" | "ARCHIVED"
  pass_percent: number
  max_attempts: number | null
  requires_lesson_percent: number
  question_count: number
  assignment_count: number
}

export interface AssessmentQuestion {
  question_version_id: string
  stem: string
  position: number
  points: number
}

export interface AssessmentAssignment {
  assignment_id: string
  title: string
  position: number
  lesson_id: string | null
  instructions?: string
  max_submissions?: number
  pass_percent?: number
  allow_resubmission?: boolean
  due_after_days?: number | null
  submission_id?: string | null
  answer_text?: string | null
  submission_status?: string | null
  score_percent?: number | null
  feedback?: string | null
  submitted_at?: string | null
}

export interface Attempt {
  id: string
  assessment_id: string
  enrollment_id: string
  kind: "QUIZ" | "ASSIGNMENT"
  title: string
  status: string
  score_percent?: number | null
  started_at: string
  submitted_at: string | null
  pass_percent: number
  learning_deadline_at: string | null
  certification_deadline_at: string | null
}

export interface AttemptQuestion {
  question_version_id: string
  stem: string
  position: number
  points: number
  selected_option_ids: string[]
  options: Choice[]
}

export interface AttemptView {
  attempt: Attempt
  questions: AttemptQuestion[]
  assignments: AssessmentAssignment[]
}

export interface Result {
  attemptId: string
  assessmentId: string
  kind: "QUIZ" | "ASSIGNMENT"
  status: string
  scorePercent: number | null
  passed: boolean
  timedOut: boolean
}

export interface AttemptHistory {
  id: string
  assessment_id: string
  title: string
  kind: "QUIZ" | "ASSIGNMENT"
  status: string
  score_percent: number | null
  passed: boolean | null
  started_at: string
  deadline_at: string
  submitted_at: string | null
}
