import { apiClient } from "@/api/client/apiClient"

const enc = encodeURIComponent

export type CertificationProgram = {
  id: string
  organization_id: string
  course_version_id: string
  author_user_id: string
  status: "DRAFT" | "PENDING_ADMIN" | "APPROVED" | "REJECTED" | "RETIRED" | string
  created_at: string
  requested_at: string | null
  approved_at: string | null
  decision_reason: string | null
  version_no: number
  course_title: string
}

export type EligibleEnrollment = {
  enrollment_id: string
  assessment_attempt_id: string | null
  evaluated_at: string
  reason: string
  learner_id: string
  completed_at: string
  certification_deadline_at: string | null
  learner_name: string
  learner_email: string
}

export const certificationApi = {
  programs: (organizationId: string) =>
    apiClient.get<CertificationProgram[]>(`/organizations/${enc(organizationId)}/certification-programs`),
  create: (versionId: string, credentialTemplate: Record<string, unknown>) =>
    apiClient.post<{ programId: string }>(`/course-versions/${enc(versionId)}/certification-programs`, { credentialTemplate }),
  submit: (programId: string) =>
    apiClient.post<{ status: string }>(`/certification-programs/${enc(programId)}/submit`),
  eligibleEnrollments: (programId: string) =>
    apiClient.get<EligibleEnrollment[]>(`/certification-programs/${enc(programId)}/eligible-enrollments`),
  issue: (programId: string, enrollmentId: string, metadataUri: string) =>
    apiClient.post<{ certificateId: string; status: "PENDING" | "ISSUED"; chainOperationId?: string }>(
      `/certification-programs/${enc(programId)}/enrollments/${enc(enrollmentId)}/issue`,
      { metadataUri },
    ),
  verify: (credentialId: string) =>
    apiClient.get<Record<string, unknown>>(`/public/certificates/${enc(credentialId)}`),
}
