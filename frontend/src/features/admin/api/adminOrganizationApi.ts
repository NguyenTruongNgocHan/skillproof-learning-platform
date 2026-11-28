import { apiClient } from "@/api/client/apiClient"
export type OrganizationReviewRow = { org_id: string; id: string; revision_no: number; display_name: string; legal_name: string; status: string; [key: string]: unknown }
export type OrganizationRevisionEvidence = { evidence_id: string; media_asset_id: string; evidence_type: string; original_filename: string; media_type: string; checksum_sha256: string; object_status: string; byte_size: number }
const e = encodeURIComponent
export const adminOrganizationApi = {
  pending: () => apiClient.get<OrganizationReviewRow[]>("/admin/organization-review-queue"),
  evidence: (organizationId: string, revisionId: string) => apiClient.get<OrganizationRevisionEvidence[]>(`/organizations/${e(organizationId)}/revisions/${e(revisionId)}/evidence`),
  revisions: async (id: string) => {
    const rows = await apiClient.get<Array<Record<string, unknown>>>(`/admin/organizations/${e(id)}/revisions`)
    return rows.map((row) => ({
      id: String(row.id), organizationId: String(row.organization_id), revisionNo: Number(row.revision_no ?? 0),
      legalName: String(row.legal_name ?? ""), displayName: String(row.display_name ?? ""), website: row.website_url == null ? null : String(row.website_url),
      industry: String(row.industry ?? ""), country: String(row.country_code ?? ""), registrationNumber: row.registration_number == null ? null : String(row.registration_number),
      contactName: String(row.contact_name ?? ""), contactEmail: String(row.contact_email ?? ""), contactPhone: row.contact_phone == null ? null : String(row.contact_phone),
      status: String(row.status) as "DRAFT" | "PENDING" | "APPROVED" | "NEEDS_INFORMATION" | "REJECTED",
      reviewerUserId: row.reviewer_user_id == null ? null : String(row.reviewer_user_id), reviewReason: row.decision_reason == null ? null : String(row.decision_reason),
      submittedAt: String(row.submitted_at ?? ""), reviewedAt: row.decided_at == null ? null : String(row.decided_at),
    }))
  },
  review: (orgId: string, revisionId: string, decision: "APPROVED" | "REJECTED" | "NEEDS_INFORMATION", reason: string) => apiClient.post(`/admin/organizations/${e(orgId)}/revisions/${e(revisionId)}/decision`, { approved: decision === "APPROVED", reason }),
}
