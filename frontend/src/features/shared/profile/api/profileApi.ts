import type { Profile } from "@/features/shared/profile/types/profile.types"
import { apiClient } from "@/api/client/apiClient"

export const profileApi = {
  async me(): Promise<Profile> {
    const [account, talent] = await Promise.all([
      apiClient.get<Record<string, unknown>>("/me/profile"),
      apiClient.get<Record<string, unknown>>("/me/talent-profile"),
    ])
    return {
      email: String(account.email ?? ""), role: String(account.role ?? ""),
      displayName: String(account.display_name ?? ""),
      headline: talent.headline == null ? "" : String(talent.headline),
      bio: talent.bio == null ? "" : String(talent.bio),
      avatarUrl: "", locale: String(account.locale ?? "vi-VN"), timezone: String(account.timezone ?? "Asia/Ho_Chi_Minh"),
    }
  },
  async update(profile: Profile): Promise<Profile> {
    await apiClient.put("/me/profile", { displayName: profile.displayName, locale: profile.locale, timezone: profile.timezone })
    const current = await apiClient.get<Record<string, unknown>>("/me/talent-profile")
    await apiClient.put("/me/talent-profile", {
      headline: profile.headline ?? null,
      bio: profile.bio ?? null,
      visibility: current.visibility ?? "PRIVATE",
      summary: current.summary ?? null,
      showCourses: Boolean(current.show_courses ?? current.showCourses),
      showSkills: Boolean(current.show_skills ?? current.showSkills),
      showCertificates: Boolean(current.show_certificates ?? current.showCertificates),
      showBattle: Boolean(current.show_battle ?? current.showBattle),
      allowOrganizationContact: Boolean(current.allow_organization_contact ?? current.allowOrganizationContact),
    })
    return { ...(await this.me()), avatarUrl: profile.avatarUrl }
  },
}
