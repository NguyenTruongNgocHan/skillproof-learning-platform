export type ProfileVisibility = "PRIVATE" | "DISCOVERABLE" | "PUBLIC"
export interface LearnerDiscoveryProfile {
  userId: string
  displayName: string
  headline: string | null
  bio: string | null
  visibility: ProfileVisibility
  summary: string | null
  showCourses: boolean
  showSkills: boolean
  showCertificates: boolean
  showBattle: boolean
  allowOrganizationContact: boolean
}
export type UpdateLearnerDiscoveryProfile = Pick<LearnerDiscoveryProfile, "headline" | "bio" | "visibility" | "summary" | "showCourses" | "showSkills" | "showCertificates" | "showBattle" | "allowOrganizationContact">
