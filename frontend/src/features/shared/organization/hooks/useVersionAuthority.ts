import { useCallback } from "react"
import { apiClient } from "@/api/client/apiClient"
import { useRemote } from "@/hooks/useRemote"
import { useOrganizationContext } from "../providers/OrganizationProvider"
/** Resolve a version to its course; never treat a version UUID as a course-scoped grant. */
export function useVersionAuthority(versionId: string | undefined | null, action: string) {
  const { can } = useOrganizationContext()
  const global = can(action)
  const remote = useRemote(
    useCallback(
      () =>
        !global && versionId
          ? apiClient.get<{ courseVersion: { course_id?: string; courseId?: string } }>(
              `/course-versions/${encodeURIComponent(versionId)}/outline`,
            )
          : Promise.resolve(null),
      [global, versionId],
    ),
  )
  const courseId = remote.data?.courseVersion.course_id ?? remote.data?.courseVersion.courseId
  return global || Boolean(courseId && can(action, "COURSE", courseId))
}
