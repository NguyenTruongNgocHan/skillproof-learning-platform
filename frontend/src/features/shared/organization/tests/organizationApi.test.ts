import { certificationApi } from "@/features/shared/certification/api/certificationApi"
import { afterEach, describe, expect, it, vi } from "vitest"

describe("organization certification API", () => {
  afterEach(() => vi.restoreAllMocks())

  it("uses the organization-scoped list and course-version create endpoints", async () => {
    const programResponse = () =>
      new Response(JSON.stringify([{ id: "program-1", status: "ACTIVE" }]), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      })
    const fetchMock = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValueOnce(programResponse())
      .mockResolvedValueOnce(programResponse())

    await certificationApi.programs("org/1")
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining("/organizations/org%2F1/certification-programs"),
      expect.objectContaining({ credentials: "include" }),
    )

    await certificationApi.create("version-1", { name: "Web foundations" })
    expect(fetchMock).toHaveBeenLastCalledWith(
      expect.stringContaining("/course-versions/version-1/certification-programs"),
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ credentialTemplate: { name: "Web foundations" } }),
      }),
    )
  })
})
