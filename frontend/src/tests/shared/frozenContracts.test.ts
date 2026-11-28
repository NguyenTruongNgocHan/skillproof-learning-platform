import { profileApi } from "@/features/shared/profile/api/profileApi"
import { afterEach, describe, expect, it, vi } from "vitest"
import { pricingApi } from "@/features/shared/pricing/api/pricingApi"
import { learnerDiscoveryApi } from "@/features/learner/discovery/api/learnerDiscoveryApi"
import { governanceApi } from "@/features/shared/organization/api/governanceApi"
import { setAccessToken } from "@/api/client/apiClient"

afterEach(() => { vi.restoreAllMocks(); setAccessToken(null) })
const response = (body: unknown) => new Response(JSON.stringify(body), { headers: { "Content-Type": "application/json" } })

describe("current backend API contracts", () => {
  it.each([
    ["GET", "/course-versions/v%2F1/sale-policy", () => pricingApi.get("v/1")],
    ["PUT", "/course-versions/v%2F1/sale-policy", () => pricingApi.save("v/1", {
      accessMode: "PUBLIC", learningPriceMinor: 10000, certificatePriceMinor: 0,
      enrollmentOpenAt: null, enrollmentCloseAt: null,
    })],
    ["GET", "/me/talent-profile", () => learnerDiscoveryApi.get()],
    ["PUT", "/me/talent-profile", () => learnerDiscoveryApi.update({ goalText: "Learn Java", interests: ["Backend"] })],
  ] as const)("uses %s %s", async (method, expectedPath, call) => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async () => response({}))
    await call()
    expect(String(fetcher.mock.calls[0][0])).toContain(expectedPath)
    expect(fetcher.mock.calls[0][1]?.method ?? "GET").toBe(method)
  })

  it("reads evidence from the specified revision relation", async () => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async () => response([{
      evidence_id: "e", media_asset_id: "m", evidence_type: "COMPANY_IMAGE",
      original_filename: "office.png", checksum_sha256: "a".repeat(64), created_at: "2026-01-01T00:00:00Z",
    }]))
    const rows = await governanceApi.verificationSnapshot("revision/1", "org/1")
    expect(String(fetcher.mock.calls[0][0])).toContain("/organizations/org%2F1/revisions/revision%2F1/evidence")
    expect(rows[0]).toMatchObject({ id: "e", organizationId: "org/1", mediaId: "m", kind: "COMPANY_IMAGE", status: "ATTACHED" })
    expect(rows[0]).not.toHaveProperty("reviewerId")
    expect(rows[0]).not.toHaveProperty("expiresAt", expect.any(String))
  })

  it("never sends role or email as profile mutations", async () => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async () => response({
      visibility: "PRIVATE", summary: null, show_courses: false, show_skills: false,
      show_certificates: false, show_battle: false, allow_organization_contact: false,
      display_name: "User", headline: "Headline", bio: "Bio",
    }))
    await profileApi.update({ email: "immutable@example.org", role: "ADMIN", displayName: "User", headline: "Headline", bio: "Bio", avatarUrl: "", locale: "en", timezone: "Asia/Ho_Chi_Minh" })
    const puts = fetcher.mock.calls.filter(([, init]) => init?.method === "PUT")
    const profileBody = JSON.parse(String(puts[0]?.[1]?.body))
    const talentBody = JSON.parse(String(puts[1]?.[1]?.body))
    expect(profileBody).not.toHaveProperty("role")
    expect(profileBody).not.toHaveProperty("email")
    expect(profileBody).toMatchObject({ displayName: "User", locale: "en", timezone: "Asia/Ho_Chi_Minh" })
    expect(talentBody).not.toHaveProperty("role")
    expect(talentBody).not.toHaveProperty("email")
    expect(talentBody.headline).toBe("Headline")
  })
})
