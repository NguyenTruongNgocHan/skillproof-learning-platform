export type Scope = "ORGANIZATION" | "COURSE" | "BANK" | "LIBRARY"
export interface Permission {
  action: string
  scope?: Scope
  active: boolean
  course_id?: string | null
  bank_id?: string | null
  library_id?: string | null
}
export const actions = [
  "COURSE_VIEW",
  "COURSE_CREATE",
  "COURSE_EDIT",
  "COURSE_PUBLISH",
  "BANK_VIEW",
  "BANK_CREATE",
  "QUESTION_EDIT",
  "QUESTION_KEY_VIEW",
  "QUESTION_REUSE",
  "PRICING_MANAGE",
  "ACCESS_MANAGE",
  "ASSIGNMENT_GRADE",
  "CERTIFICATE_ISSUE",
  "CERTIFICATE_REVOKE",
  "LIBRARY_EDIT",
  "LIBRARY_PUBLISH",
  "VIEW_AUDIT",
  "VIEW_ANALYTICS",
  "TALENT_DISCOVER",
  "TALENT_CONTACT",
  "BATTLE_POOL_MANAGE",
] as const
export function permits(
  rows: Permission[],
  action: string,
  scope: Scope = "ORGANIZATION",
  resource?: string,
): boolean {
  const direct = rows.some(
    (p) =>
      p.active &&
      p.action === action &&
      ((!p.course_id && !p.bank_id && !p.library_id) ||
        ((scope === "COURSE"
          ? p.course_id
          : scope === "BANK"
            ? p.bank_id
            : scope === "LIBRARY"
              ? p.library_id
              : null) === resource &&
          Boolean(resource))),
  )
  if (direct) return true
  if (action === "COURSE_VIEW")
    return (
      permits(rows, "COURSE_EDIT", scope, resource) ||
      permits(rows, "COURSE_PUBLISH", scope, resource)
    )
  if (action === "BANK_VIEW")
    return (
      permits(rows, "QUESTION_EDIT", scope, resource) ||
      permits(rows, "QUESTION_KEY_VIEW", scope, resource)
    )
  return false
}
export function anyPermission(rows: Permission[], action: string) {
  return rows.some((p) => p.active && p.action === action)
}
