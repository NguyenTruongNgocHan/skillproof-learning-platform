import { useCallback, useState } from "react"
import { Link } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import { useAction, useRemote } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import AppShell from "@/layouts/AppShell"
import AdminPageHeader from "../components/AdminPageHeader"
import "../styles/admin-console.css"

type FeedbackReport = {
  id: string
  course_id: string
  course_slug: string
  reporter_name: string
  target_type: "COURSE" | "REVIEW" | "COMMENT"
  target_summary: string | null
  reason_code: string
  details: string | null
  status: "OPEN" | "RESOLVED" | "REJECTED"
  created_at: string
  decision_reason: string | null
}

export default function AdminFeedbackModerationPage() {
  useUiLocale()
  const [status, setStatus] = useState<"OPEN" | "RESOLVED" | "REJECTED">("OPEN")
  const [selectedId, setSelectedId] = useState("")
  const [decision, setDecision] = useState<"RESOLVED" | "REJECTED">("RESOLVED")
  const [hideTarget, setHideTarget] = useState(false)
  const [reason, setReason] = useState("")
  const queue = useRemote(useCallback(() => apiClient.get<FeedbackReport[]>(
    `/admin/course-feedback-reports?status=${status}&limit=50&offset=0`,
  ), [status]))
  const selected = queue.data?.find((report) => report.id === selectedId)
  const action = useAction(queue.reload)

  return <AppShell><section className="adm-page">
    <AdminPageHeader eyebrow={tr("Course governance")} title={tr("Feedback moderation")} description={tr("Review learner reports on courses, reviews and course comment threads.")} />
    <div className="adm-toolbar">
      <label>{tr("Status")}<select value={status} onChange={(event) => { setStatus(event.target.value as typeof status); setSelectedId("") }}>
        <option value="OPEN">{tr("OPEN")}</option><option value="RESOLVED">{tr("RESOLVED")}</option><option value="REJECTED">{tr("REJECTED")}</option>
      </select></label>
      <Link className="adm-btn" to="/admin/community">{tr("Community reports")}</Link>
    </div>
    <RemoteState {...queue} retry={queue.reload} />
    <section className="adm-panel">
      <div className="adm-table-wrap"><table className="adm-table">
        <thead><tr><th>{tr("Target")}</th><th>{tr("Reporter")}</th><th>{tr("Reason")}</th><th>{tr("Submitted")}</th><th>{tr("Status")}</th><th>{tr("Action")}</th></tr></thead>
        <tbody>{queue.data?.map((report) => <tr key={report.id}>
          <td><strong>{tr(report.target_type)}</strong><small>{report.course_slug} · {report.target_summary ?? report.course_id}</small></td>
          <td>{report.reporter_name}</td>
          <td>{report.reason_code}<small>{report.details}</small></td>
          <td>{report.created_at ? new Date(report.created_at).toLocaleString() : "—"}</td>
          <td>{tr(report.status)}</td>
          <td><Button variant="outline" onClick={() => { setSelectedId(report.id); setReason(report.decision_reason ?? ""); setHideTarget(false) }}>{tr("Review")}</Button></td>
        </tr>)}</tbody>
      </table></div>
      {!queue.loading && !queue.error && queue.data?.length === 0 && <p className="adm-empty">{tr("No reports in this queue.")}</p>}
    </section>
    {selected && <section className="adm-panel adm-governance-detail">
      <div className="adm-panel-heading"><div><p className="adm-eyebrow">{tr("Report details")}</p><h2>{tr(selected.target_type)} · {selected.course_slug}</h2></div><Button variant="outline" onClick={() => setSelectedId("")}>{tr("Close")}</Button></div>
      <p><strong>{tr("Reported content")}</strong><br />{selected.target_summary ?? selected.course_id}</p>
      <p><strong>{tr("Reason")}</strong> · {selected.reason_code}<br />{selected.details}</p>
      {status === "OPEN" && <form className="adm-form" onSubmit={(event) => {
        event.preventDefault()
        void action.run(() => apiClient.post(`/admin/course-feedback-reports/${encodeURIComponent(selected.id)}/decision`, {
          status: decision, decisionReason: reason.trim(), hideTarget,
        }).then(() => setSelectedId("")), tr("Moderation decision saved."))
      }}>
        <label>{tr("Decision")}<select value={decision} onChange={(event) => setDecision(event.target.value as typeof decision)}><option value="RESOLVED">{tr("Resolve report")}</option><option value="REJECTED">{tr("Reject report")}</option></select></label>
        <label className="adm-checkbox"><input type="checkbox" checked={hideTarget} onChange={(event) => setHideTarget(event.target.checked)} />{tr("Hide or archive reported target")}</label>
        {hideTarget && selected.target_type === "COURSE" && <p className="adm-warning" role="alert">{tr("This action archives the course and removes it from the public catalog.")}</p>}
        <label>{tr("Decision reason")}<textarea required maxLength={2000} value={reason} onChange={(event) => setReason(event.target.value)} /></label>
        <Button type="submit" disabled={action.busy || reason.trim().length < 2}>{tr("Save decision")}</Button>
        <ActionNotice {...action} />
      </form>}
      {status !== "OPEN" && <p>{tr("Decision")}: {selected.decision_reason ?? "—"}</p>}
    </section>}
  </section></AppShell>
}
