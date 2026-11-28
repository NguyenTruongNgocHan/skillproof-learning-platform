import type { LearnerDiscoveryProfile, UpdateLearnerDiscoveryProfile } from "@/features/learner/discovery/types/learnerDiscovery.types"
import { apiClient } from "@/api/client/apiClient"
type Row = Record<string, unknown>
const normalize = (row: Row): LearnerDiscoveryProfile => ({
  userId: String(row.user_id ?? row.userId ?? ""), displayName: String(row.display_name ?? row.displayName ?? ""),
  headline: (row.headline ?? null) as string | null, bio: (row.bio ?? null) as string | null,
  visibility: String(row.visibility ?? "PRIVATE").toUpperCase() as LearnerDiscoveryProfile["visibility"],
  summary: (row.summary ?? null) as string | null,
  showCourses: Boolean(row.show_courses ?? row.showCourses), showSkills: Boolean(row.show_skills ?? row.showSkills),
  showCertificates: Boolean(row.show_certificates ?? row.showCertificates), showBattle: Boolean(row.show_battle ?? row.showBattle),
  allowOrganizationContact: Boolean(row.allow_organization_contact ?? row.allowOrganizationContact),
})
export const learnerDiscoveryApi = {
  async get(): Promise<LearnerDiscoveryProfile> { return normalize(await apiClient.get<Row>("/me/talent-profile")) },
  async update(input: UpdateLearnerDiscoveryProfile): Promise<LearnerDiscoveryProfile> { return normalize(await apiClient.put<Row>("/me/talent-profile", input)) },
  async clear(): Promise<void> { throw new Error("The backend does not expose a talent profile reset endpoint.") },
}
