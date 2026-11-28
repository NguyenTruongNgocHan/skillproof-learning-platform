import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { MemoryRouter } from "react-router-dom"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { CourseSettings } from "../components/CourseSettings"
import type { CourseOutline } from "../types/course.types"
const api = vi.hoisted(() => ({ edit: vi.fn(), policy: vi.fn() }))
vi.mock("../api/courseApi", () => ({ courseApi: api }))
vi.mock("@/features/shared/organization/providers/OrganizationProvider", () => ({
  useOrganizationContext: () => ({ setDirty: vi.fn(), can: () => true }),
}))
const course = { id: "course", slug: "course", title: "Saved title", summary: "Saved summary" }
const outline: CourseOutline = {
  version: { id: "version", course_id: "course", version_no: 1, status: "DRAFT", learning_duration_days: 30, certification_deadline_days: 60, completion_min_lesson_percent: 80, certificate_enabled: false },
  modules: [],
  policy: { learning_duration_days: 30, certification_deadline_days: 60, completion_min_lesson_percent: 80, certificate_enabled: false },
  offer: { accessMode: "PUBLIC", priceVnd: 0, certificationPriceVnd: 0 },
}
beforeEach(() => {
  api.edit.mockReset().mockResolvedValue({})
  api.policy.mockReset().mockResolvedValue({})
})
afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})
function open(value = outline) {
  render(
    <MemoryRouter>
      <CourseSettings course={course} outline={value} refresh={vi.fn()} />
    </MemoryRouter>,
  )
}
describe("settings form safety", () => {
  it("edits the configured learning and certification deadlines", () => {
    open()
    expect(screen.getByLabelText("Learning deadline after enrollment (days; blank means no deadline)")).toHaveValue(30)
    expect(screen.getByLabelText("Certification deadline after enrollment (days; blank means no deadline)")).toHaveValue(60)
    fireEvent.change(screen.getByLabelText("Learning deadline after enrollment (days; blank means no deadline)"), { target: { value: "45" } })
    fireEvent.click(screen.getByRole("button", { name: "Save completion policy" }))
    return waitFor(() => expect(api.policy).toHaveBeenCalledWith("version", expect.objectContaining({ learningDurationDays: 45 })))
  })
  it("does not discard another unsaved settings form without confirmation", () => {
    vi.spyOn(window, "confirm").mockReturnValue(false)
    open()
    fireEvent.change(screen.getByLabelText("Title"), { target: { value: "Unsaved title" } })
    fireEvent.change(screen.getByLabelText("Minimum lesson completion (%)"), { target: { value: "90" } })
    fireEvent.click(screen.getByRole("button", { name: "Save completion policy" }))
    expect(api.policy).not.toHaveBeenCalled()
    expect(screen.getByLabelText("Title")).toHaveValue("Unsaved title")
  })
  it("saves certificate permission only as course configuration", async () => {
    open()
    fireEvent.click(screen.getByRole("checkbox", { name: "This course may issue a certificate after issuer approval" }))
    fireEvent.click(screen.getByRole("button", { name: "Save completion policy" }))
    await waitFor(() =>
      expect(api.policy).toHaveBeenCalledWith("version", expect.objectContaining({ certificateEnabled: true })),
    )
  })
  it("keeps published settings immutable", () => {
    open({ ...outline, version: { ...outline.version, status: "PUBLISHED" } })
    expect(screen.getByLabelText("Title")).toBeDisabled()
    expect(screen.queryByRole("button", { name: "Save details" })).not.toBeInTheDocument()
  })
})
