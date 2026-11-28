import { useCallback } from "react"
import { WorkspacePage, Empty, Status } from "@/components/workspace/WorkspacePage"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { useT } from "@/locales/index"
import { personalActivityApi } from "../../../shared/operations/api/personalActivityApi"

export default function PersonalActivityPage() {
  const t = useT()
  const remote = useRemote(useCallback(() => personalActivityApi.page(0), []))
  return (
    <WorkspacePage title={t("My platform activity")}>
      <p>{t("Study sessions recorded for your enrollments. Active time is credited from server timestamps; this is not an API request audit log.")}</p>
      <RemoteState {...remote} retry={remote.reload} />
      {!remote.loading && remote.data?.length === 0 && <Empty title={t("No activity recorded yet")} />}
      <div className="freeze-table-wrap"><table className="freeze-table">
        <thead><tr><th>{t("Started")}</th><th>{t("Enrollment")}</th><th>{t("Learning target")}</th><th>{t("Status")}</th><th>{t("Credited time")}</th></tr></thead>
        <tbody>{remote.data?.map((item) => <tr key={item.id}><td>{new Date(item.startedAt).toLocaleString()}</td><td><code>{item.enrollmentId}</code></td><td>{item.targetType} · <code>{item.targetId}</code></td><td><Status value={item.status} /></td><td>{Math.floor(item.activeSeconds / 60)} {t("min")}</td></tr>)}</tbody>
      </table></div>
      {remote.data && remote.data.length >= 200 && <p>{t("The backend returns the latest 200 learning sessions.")}</p>}
    </WorkspacePage>
  )
}
