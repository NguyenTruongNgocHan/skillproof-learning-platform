import { useCallback, useState } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { courseApi } from "@/features/shared/course/api/courseApi"
import { organizationApi } from "../../../shared/organization/api/organizationApi"
import { useOrganizationContext } from "../../../shared/organization/providers/OrganizationProvider"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Field } from "@/components/workspace/WorkspacePage"
import Button from "@/components/ui/Button"

const coursePermissions = ["EDIT", "PUBLISH", "GRADE_ASSIGNMENTS", "MANAGE_PRICING", "ISSUE_CERTIFICATES"] as const
export default function ScopedPermissionsPage() {
  useUiLocale()
  const { organization, isOwner, refresh } = useOrganizationContext()
  const org = organization?.id ?? ""
  const members = useRemote(useCallback(() => org ? organizationApi.members(org) : Promise.resolve([]), [org]))
  const courses = useRemote(useCallback(() => org ? courseApi.list(org) : Promise.resolve([]), [org]))
  const [membershipId, setMembershipId] = useState("")
  const [courseId, setCourseId] = useState("")
  const [permission, setPermission] = useState<(typeof coursePermissions)[number]>("GRADE_ASSIGNMENTS")
  const [operation, setOperation] = useState<"GRANT" | "REVOKE">("GRANT")
  const action = useAction(() => { void refresh() })
  return <WorkspacePage title={tr("Course permissions")}>
    <section className="sporg-card">
      <p>{tr("Delegate a course-scoped permission to an active organization member. The current backend supports course grants; it does not expose an API to list existing course grants or the effective permissions of another member.")}</p>
      <RemoteState {...members} retry={members.reload} /><RemoteState {...courses} retry={courses.reload} />
    </section>
    <ActionNotice {...action} />
    {isOwner && <form className="sporg-card sporg-form" onSubmit={(event) => {
      event.preventDefault()
      if (!membershipId || !courseId) return
      void action.run(() => operation === "GRANT"
        ? organizationApi.grantCourse(org, membershipId, courseId, permission)
        : organizationApi.revokeCourse(org, membershipId, courseId, permission),
      tr(operation === "GRANT" ? "Course permission granted." : "Course permission revoked."))
    }}>
      <div className="freeze-grid">
        <Field label={tr("Active member")}><select required value={membershipId} onChange={(event) => setMembershipId(event.target.value)}><option value="">{tr("Select member")}</option>{members.data?.filter((member) => member.active && member.user_id !== organization?.ownerUserId).map((member) => <option key={member.membership_id} value={member.membership_id}>{member.email}</option>)}</select></Field>
        <Field label={tr("Course")}><select required value={courseId} onChange={(event) => setCourseId(event.target.value)}><option value="">{tr("Select course")}</option>{courses.data?.map((course) => <option key={course.id} value={course.id}>{course.title}</option>)}</select></Field>
        <Field label={tr("Permission")}><select value={permission} onChange={(event) => setPermission(event.target.value as typeof permission)}>{coursePermissions.map((value) => <option key={value} value={value}>{tr(value)}</option>)}</select></Field>
        <Field label={tr("Action")}><select value={operation} onChange={(event) => setOperation(event.target.value as typeof operation)}><option value="GRANT">{tr("Grant")}</option><option value="REVOKE">{tr("Revoke")}</option></select></Field>
      </div>
      <Button type="submit" disabled={action.busy || !membershipId || !courseId}>{tr(operation === "GRANT" ? "Save grant" : "Revoke grant")}</Button>
    </form>}
  </WorkspacePage>
}
