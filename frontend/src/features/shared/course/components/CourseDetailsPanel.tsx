import { useCallback } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { Facts, Status } from "@/components/workspace/WorkspacePage"

type VersionOutline = { courseVersion: Record<string, unknown>; items: Record<string, unknown>[] }
const text = (row: Record<string, unknown>, ...keys: string[]) => String(keys.map((key) => row[key]).find((value) => value != null) ?? "—")

export function CourseDetailsPanel({ versionId }: { versionId: string }) {
  useUiLocale()
  const remote = useRemote(useCallback(() => apiClient.get<VersionOutline>(`/course-versions/${encodeURIComponent(versionId)}/outline`), [versionId]))
  const version = remote.data?.courseVersion ?? {}
  const items = remote.data?.items ?? []
  return <section className="sporg-card"><h2>{tr("Course version details")}</h2><RemoteState {...remote} retry={remote.reload} />
    {remote.data && <>
      <Facts items={[[tr("Version"), text(version, "version_no", "versionNo")], [tr("Status"), <Status value={text(version, "status")} />], [tr("Course"), text(version, "course_id", "courseId")], [tr("Title"), text(version, "title")], [tr("Learning deadline (days)"), text(version, "learning_duration_days", "learningDurationDays")], [tr("Certification deadline (days)"), text(version, "certification_deadline_days", "certificationDeadlineDays")], [tr("Cover media asset"), text(version, "cover_media_asset_id", "coverMediaAssetId")]]} />
      <p>{tr("Course version outline loaded from the current authoring API.")}</p>
      <div className="sporg-table-scroll"><table><thead><tr><th>{tr("Module")}</th><th>{tr("Lesson")}</th><th>{tr("Resource")}</th><th>{tr("Quiz")}</th><th>{tr("Assignment")}</th></tr></thead><tbody>{items.map((item, index) => <tr key={String(item.lesson_id ?? item.module_id ?? index)}><td>{text(item, "module_title")}</td><td>{text(item, "lesson_title")}</td><td>{text(item, "resource_title", "resource_label")}</td><td>{text(item, "lesson_quiz_id")}</td><td>{text(item, "assignment_title", "assignment_id")}</td></tr>)}</tbody></table></div>
    </>}
  </section>
}
