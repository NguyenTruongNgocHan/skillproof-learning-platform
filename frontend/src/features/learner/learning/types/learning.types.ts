export interface Path {
  id: string
  organization_id: string
  slug: string
  title: string
  summary: string
  organization_name?: string
  version_id?: string
  current_version_id?: string
  draft_version_id?: string
  version_no?: number
}

export interface Version {
  id: string
  course_id: string
  version_no: number
  status: "DRAFT" | "PUBLISHED" | "ARCHIVED"
  published_at?: string | null
}

export interface Resource {
  id: string
  libraryResourceId?: string | null
  module_id?: string
  position: number
  kind: "ARTICLE" | "LINK" | "VIDEO" | "FILE" | "AUDIO" | "IMAGE"
  title: string
  body: string | null
  url: string | null
  required: boolean
  completed?: boolean
}

export interface Module {
  id: string
  version_id?: string
  position: number
  title: string
  lessons: {
    id: string
    position: number
    title: string
    body: string
    completed: boolean
    resources: Resource[]
    lessonQuizId?: string | null
    assignmentId?: string | null
  }[]
}

export interface Enrollment {
  id: string
  learner_id: string
  course_id: string
  course_version_id?: string
  version_id: string
  status: "ACTIVE" | "COMPLETED" | "EXPIRED" | "SUSPENDED" | string
  title: string
  summary: string
  version_no: number
  enrolled_at: string
  learning_deadline_at?: string | null
  certification_deadline_at?: string | null
  certificate_price_minor?: number
  certification_program_id?: string | null
  certificate_eligibility_status?: "ELIGIBLE" | "INELIGIBLE" | "ISSUED" | "EXPIRED" | null
  certificate_eligibility_reason?: string | null
  certificate_fee_paid?: boolean
}

export interface Progress {
  totalLessons: number
  completedLessons: number
  officialAssessments: number
  passedAssessments: number
  completed: boolean
}

export interface Course {
  enrollment: Enrollment
  modules: Module[]
  progress: Progress
}
