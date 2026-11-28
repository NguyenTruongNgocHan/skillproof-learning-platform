import { describe, it, expect } from "vitest"
import { permits, type Permission } from "../types/permissions"
describe("resource permission boundaries", () => {
  const rows: Permission[] = [
    { action: "COURSE_EDIT", course_id: "course-a", active: true },
    { action: "QUESTION_REUSE", bank_id: "bank-a", active: true },
    { action: "QUESTION_KEY_VIEW", bank_id: "bank-b", active: false },
  ]
  it("does not promote a course grant to organization authority", () => {
    expect(permits(rows, "COURSE_EDIT")).toBe(false)
    expect(permits(rows, "COURSE_EDIT", "COURSE", "course-b")).toBe(false)
  })
  it("editing includes reading only within the granted resource", () => {
    expect(permits(rows, "COURSE_VIEW", "COURSE", "course-a")).toBe(true)
    expect(permits(rows, "COURSE_VIEW", "COURSE", "course-b")).toBe(false)
  })
  it("reuse never grants bank contents or answer keys", () => {
    expect(permits(rows, "BANK_VIEW", "BANK", "bank-a")).toBe(false)
    expect(permits(rows, "QUESTION_KEY_VIEW", "BANK", "bank-a")).toBe(false)
  })
  it("inactive grants cannot expose keys", () =>
    expect(permits(rows, "QUESTION_KEY_VIEW", "BANK", "bank-b")).toBe(false))
  it("organization grants apply to resources without crossing actions", () => {
    const org: Permission[] = [{ action: "COURSE_PUBLISH", active: true }]
    expect(permits(org, "COURSE_VIEW", "COURSE", "course-a")).toBe(true)
    expect(permits(org, "COURSE_EDIT", "COURSE", "course-a")).toBe(false)
  })
})
