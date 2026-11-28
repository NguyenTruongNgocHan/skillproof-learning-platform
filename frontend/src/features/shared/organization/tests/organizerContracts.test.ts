import { safeDestination } from "@/features/shared/auth/utils/authDestination"
import { certificationApi } from "@/features/shared/certification/api/certificationApi"
import { organizationApi } from "@/features/shared/organization/api/organizationApi"
import { setAccessToken } from "@/api/client/apiClient"
import { afterEach, describe, expect, it, vi } from "vitest"
const response = (body: unknown) =>
  new Response(JSON.stringify(body), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  })
afterEach(() => {
  vi.restoreAllMocks()
  setAccessToken(null)
})
describe("Organizer contracts", () => {
  it("saves a draft and explicitly submits it", async () => {
    let organizationReads = 0
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
      const path = new URL(String(input)).pathname
      if (path === "/api/v1/organizations" && (!init?.method || init.method === "GET")) return response(++organizationReads === 1 ? [] : [{ id: "org", status: "DRAFT" }])
      if (path === "/api/v1/organizations" && init?.method === "POST") return response({ organizationId: "org" })
      return response({ submitted: true })
    })
    await organizationApi.saveDraft({
      legalName: "Example",
      displayName: "Example",
      industry: "Education",
      country: "VN",
      contactName: "Owner",
      contactEmail: "owner@example.org",
    })
    expect(fetcher).toHaveBeenLastCalledWith(
      expect.stringContaining("/organizations"),
      expect.objectContaining({ method: "POST" }),
    )
    await organizationApi.submit()
    expect(fetcher).toHaveBeenLastCalledWith(
      expect.stringContaining("/organizations/org/submit-review"),
      expect.objectContaining({ method: "POST" }),
    )
  })
  it("previews invitation metadata without accepting it", async () => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async () => response({ organizationId: "org", organizationName: "Example", status: "PENDING", expiresAt: "2026-12-01T00:00:00Z" }))
    await organizationApi.previewInvitation("token-one")
    expect(fetcher).toHaveBeenLastCalledWith(
      expect.stringContaining("/organization-invitations/token-one"),
      expect.objectContaining({ credentials: "include" }),
    )
    expect(fetcher).toHaveBeenCalledOnce()
  })
  it("loads eligible enrollments for an approved certification program", async () => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async () => response([]))
    await certificationApi.eligibleEnrollments("program/one")
    expect(fetcher).toHaveBeenLastCalledWith(
      expect.stringContaining("/certification-programs/program%2Fone/eligible-enrollments"),
      expect.objectContaining({ credentials: "include" }),
    )
  })
  it("issues a certificate through the program and enrollment route", async () => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async () => response({ certificateId: "certificate-1", status: "PENDING" }))
    await certificationApi.issue("program/one", "enrollment/one", "ipfs://metadata")
    expect(fetcher).toHaveBeenLastCalledWith(
      expect.stringContaining("/certification-programs/program%2Fone/enrollments/enrollment%2Fone/issue"),
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ metadataUri: "ipfs://metadata" }),
      }),
    )
  })
  it.each(["https://evil.example", "//evil.example", "/\\evil.example", "/\r\nunsafe"])(
    "rejects unsafe return destination %s",
    (value) => expect(safeDestination(value)).toBeNull(),
  )
  it("retains an internal invitation return path", () =>
    expect(safeDestination("/organizer/invitations/token/accept")).toBe(
      "/organizer/invitations/token/accept",
    ))
})
