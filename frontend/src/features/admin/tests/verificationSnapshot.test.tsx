import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { MemoryRouter } from "react-router-dom"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import AdminOrganizationReviewPage from "../pages/AdminOrganizationReviewPage"
import { setAccessToken } from "@/api/client/apiClient"

vi.mock("@/layouts/AppShell", () => ({ default: ({ children }: { children: React.ReactNode }) => <div>{children}</div> }))

const organization = { org_id: "org", id: "revision", revision_no: 2, display_name: "Organization", legal_name: "Legal", country_code: "VN", industry: "Education", status: "PENDING", contact_name: "Owner", contact_email: "owner@example.test" }
const imageRows = (hashes: string[]) => hashes.map((checksum_sha256, index) => ({ evidence_id: `e${index}`, media_asset_id: `m${index}`, evidence_type: "COMPANY_IMAGE", original_filename: `image-${index}.png`, media_type: "IMAGE", checksum_sha256, object_status: "AVAILABLE", byte_size: 100 }))
let evidence = imageRows(["a", "b", "c"])
let fetcher: ReturnType<typeof vi.spyOn>

beforeEach(() => {
  evidence = imageRows(["a", "b", "c"])
  fetcher = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
    const path = new URL(String(input)).pathname
    const body: unknown = path.endsWith("/admin/organization-review-queue") ? [organization]
      : path.endsWith("/organizations/org/revisions/revision/evidence") ? evidence
      : path.endsWith("/admin/organizations/org/revisions/revision/decision") ? { decided: true }
      : (() => { throw new Error(`Unexpected request ${path} ${String(init?.method ?? "GET")}`) })()
    return new Response(JSON.stringify(body), { headers: { "Content-Type": "application/json" } })
  })
  setAccessToken("test-token")
})
afterEach(() => { cleanup(); vi.restoreAllMocks(); setAccessToken(null) })

async function openReview() {
  render(<MemoryRouter><AdminOrganizationReviewPage /></MemoryRouter>)
  fireEvent.click(await screen.findByRole("button", { name: "View details" }))
  await screen.findByText("image-0.png")
  fireEvent.change(screen.getByLabelText("Decision reason"), { target: { value: "Evidence reviewed" } })
}

describe("organization revision evidence review", () => {
  it("loads evidence for the selected revision and allows approval with three distinct available images", async () => {
    await openReview()
    expect(screen.getByText("Distinct company images: 3")).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Approve" })).toBeEnabled()
    expect(fetcher.mock.calls.some(([url]) => String(url).endsWith("/organizations/org/revisions/revision/evidence"))).toBe(true)
  })

  it("blocks approval when three image assets have duplicate file content", async () => {
    evidence = imageRows(["same", "same", "same"])
    await openReview()
    expect(screen.getByText("Distinct company images: 1")).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Approve" })).toBeDisabled()
  })

  it("submits the decision against the selected revision id", async () => {
    await openReview()
    fireEvent.click(screen.getByRole("button", { name: "Approve" }))
    await waitFor(() => expect(fetcher.mock.calls.some(([url, init]) => String(url).endsWith("/admin/organizations/org/revisions/revision/decision") && init?.method === "POST")).toBe(true))
  })
})
