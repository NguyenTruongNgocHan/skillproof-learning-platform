import { apiClient } from "@/api/client/apiClient"
import type { EvidenceDocument } from "../types/governance.types"

const encode = encodeURIComponent

interface EvidenceRow extends Record<string, unknown> {
  evidence_id?: string
  media_asset_id?: string
  evidence_type?: string
  original_filename?: string
  checksum_sha256?: string | null
  created_at?: string
}

export const governanceApi = {
  verificationSnapshot: (revisionId: string, organizationId: string) =>
    governanceApi.evidence(organizationId, revisionId),

  async evidence(organizationId: string, revisionId: string): Promise<EvidenceDocument[]> {
    const rows = await apiClient.get<EvidenceRow[]>(
      `/organizations/${encode(organizationId)}/revisions/${encode(revisionId)}/evidence`,
    )
    return rows.map((row) => ({
      id: String(row.evidence_id ?? row.id),
      organizationId,
      mediaId: String(row.media_asset_id),
      sha256: row.checksum_sha256 == null ? undefined : String(row.checksum_sha256),
      kind: String(row.evidence_type),
      purpose: "VERIFICATION",
      title: String(row.original_filename ?? "Evidence file"),
      expiresAt: null,
      status: "ATTACHED",
      reason: null,
      createdAt: String(row.created_at ?? ""),
    }))
  },

  attachEvidence: (
    organizationId: string,
    revisionId: string,
    mediaAssetId: string,
    evidenceType: string,
  ) =>
    apiClient.post(
      `/organizations/${encode(organizationId)}/revisions/${encode(revisionId)}/evidence`,
      { mediaAssetId, evidenceType },
    ),

  removeEvidence: (organizationId: string, revisionId: string, evidenceId: string) =>
    apiClient.delete(
      `/organizations/${encode(organizationId)}/revisions/${encode(revisionId)}/evidence/${encode(evidenceId)}`,
    ),

  createIssuerApplication: (organizationId: string) =>
    apiClient.post<{ applicationId: string }>(
      `/organizations/${encode(organizationId)}/issuer-applications`,
    ),

  addIssuerEvidence: (applicationId: string, mediaAssetId: string, evidenceType: string) =>
    apiClient.post(`/issuer-applications/${encode(applicationId)}/evidence`, {
      mediaAssetId,
      evidenceType,
    }),

  submitIssuerApplication: (applicationId: string) =>
    apiClient.post<{ status: string }>(`/issuer-applications/${encode(applicationId)}/submit`),

  issuerReviewQueue: () => apiClient.get<Record<string, unknown>[]>("/admin/issuer-applications"),

  issuerEvidenceForReview: (applicationId: string) =>
    apiClient.get<Record<string, unknown>[]>(
      `/admin/issuer-applications/${encode(applicationId)}/evidence`,
    ),

  decideIssuerApplication: (applicationId: string, approved: boolean, reason: string) =>
    apiClient.post(`/admin/issuer-applications/${encode(applicationId)}/decision`, {
      approved,
      reason,
    }),
}
