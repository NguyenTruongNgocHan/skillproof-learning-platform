import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest"
import { AssessmentEditor } from "../components/AssessmentEditor"
import { CourseAssessments } from "../components/CourseAssessments"
import type { Assessment } from "../types/quiz.types"

const fixture = vi.hoisted(() => ({
  status: "PUBLISHED",
  edit: vi.fn(),
  assignments: vi.fn(),
  assessments: vi.fn(),
}))
vi.mock("@/features/shared/organization/providers/OrganizationProvider", () => ({ useOrganizationContext: () => ({ setDirty: vi.fn() }) }))
vi.mock("../api/quizApi", () => ({ quizApi: {
  assessmentQuestions: async () => [], assessmentAssignments: async () => [],
  banks: async () => [], questions: async () => [], assignments: fixture.assignments,
  assessments: fixture.assessments, editAssessment: fixture.edit,
  createAssessment: vi.fn(async () => ({ id: "draft" })), attach: vi.fn(), attachAssignment: vi.fn(),
  publish: vi.fn(), deleteAssessment: vi.fn(), detach: vi.fn(),
} }))

const assessment: Assessment = {
  id: "a", version_id: "v", kind: "QUIZ", title: "Official", status: "PUBLISHED",
  pass_percent: 60, max_attempts: 1, requires_lesson_percent: 100, question_count: 0, assignment_count: 0,
}
beforeEach(() => {
  fixture.status = "PUBLISHED"
  fixture.edit.mockReset().mockResolvedValue({})
  fixture.assignments.mockReset().mockResolvedValue([])
  fixture.assessments.mockReset().mockImplementation(async () => [{ ...assessment, status: fixture.status }])
})
afterEach(() => { cleanup(); vi.restoreAllMocks() })

describe("course-version assessment authoring", () => {
  it("keeps a published assessment immutable", async () => {
    render(<AssessmentEditor assessment={assessment} editable />)
    expect(screen.queryByLabelText("Title")).not.toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Save assessment settings" })).not.toBeInTheDocument()
    await waitFor(() => expect(screen.getByText("No questions attached yet.")).toBeInTheDocument())
  })

  it("loads a persisted draft and saves its current settings", async () => {
    render(<AssessmentEditor assessment={{ ...assessment, status: "DRAFT" }} editable />)
    const title = await screen.findByLabelText("Title")
    fireEvent.change(title, { target: { value: "Updated final quiz" } })
    fireEvent.click(screen.getByRole("button", { name: "Save assessment settings" }))
    await waitFor(() => expect(fixture.edit).toHaveBeenCalledWith("a", expect.objectContaining({ title: "Updated final quiz" })))
  })

  it("loads saved assessments and never offers a fake reopen action", async () => {
    fixture.assignments.mockResolvedValue([])
    render(<CourseAssessments versionId="v" editable={false} />)
    await screen.findByText(/Official · PUBLISHED/)
    expect(screen.queryByRole("button", { name: /reopen/i })).not.toBeInTheDocument()
    expect(fixture.assessments).toHaveBeenCalledWith("v")
  })
})
