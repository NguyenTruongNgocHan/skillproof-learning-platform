import { useCallback, useState } from "react"
import { t as tr, useLocale as useUiLocale, useT } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import AppShell from "@/layouts/AppShell"
import AdminPageHeader from "../components/AdminPageHeader"
import AdminTable, { type Column } from "../components/AdminTable"
import AdminDialog from "../components/AdminDialog"
import AdminStatusBadge from "../components/AdminStatusBadge"
import "../styles/admin-console.css"

interface IssuerApplication { id: string; organization_id: string; submitted_by_user_id: string; status: string; submitted_at: string }
interface IssuerEvidence { id: string; media_asset_id: string; evidence_type: string; original_filename: string; media_type: string; content_type: string; byte_size: number }
const columns: Column<IssuerApplication>[] = [
  { key: "organization", label: "Organization ID", render: (row) => <span className="adm-primary-cell">{row.organization_id}</span>, sortValue: (row) => row.organization_id },
  { key: "requester", label: "Submitted by", render: (row) => row.submitted_by_user_id, sortValue: (row) => row.submitted_by_user_id },
  { key: "submitted", label: "Submitted at", render: (row) => row.submitted_at ? new Date(row.submitted_at).toLocaleString() : "—", sortValue: (row) => row.submitted_at },
  { key: "status", label: "Status", render: (row) => <AdminStatusBadge value={row.status} />, sortValue: (row) => row.status },
]
export default function AdminIssuerReviewPage() {
  useUiLocale()
  const t = useT()
  const pending = useRemote(useCallback(() => apiClient.get<IssuerApplication[]>("/admin/issuer-applications"), []))
  const [selected, setSelected] = useState<IssuerApplication | null>(null)
  const [evidence, setEvidence] = useState<IssuerEvidence[]>([])
  const [evidenceLoading, setEvidenceLoading] = useState(false)
  const [evidenceError, setEvidenceError] = useState("")
  const [reason, setReason] = useState("")
  const action = useAction(pending.reload)
  async function decide(approved: boolean) {
    if (!selected || !reason.trim()) return
    await action.run(() => apiClient.post(`/admin/issuer-applications/${encodeURIComponent(selected.id)}/decision`, { approved, reason: reason.trim() }), t("Issuer application decision saved"))
    setSelected(null)
  }
  async function openApplication(row: IssuerApplication) {
    setSelected(row); setReason(""); setEvidence([]); setEvidenceError(""); setEvidenceLoading(true)
    try { setEvidence(await apiClient.get<IssuerEvidence[]>(`/admin/issuer-applications/${encodeURIComponent(row.id)}/evidence`)) }
    catch (error) { setEvidenceError(error instanceof Error ? error.message : t("Could not load issuer evidence")) }
    finally { setEvidenceLoading(false) }
  }
  async function openEvidence(assetId: string) {
    try {
      const result = await apiClient.get<{ url: string }>(`/media/assets/${encodeURIComponent(assetId)}/download-url`)
      window.open(result.url, "_blank", "noopener,noreferrer")
    } catch (error) { setEvidenceError(error instanceof Error ? error.message : t("Could not open evidence file")) }
  }
  return <AppShell><section className="adm-page">
    <AdminPageHeader eyebrow={tr("Certificate governance")} title={tr("Issuer application review")} description={tr("Approve or reject organization requests to issue course certificates.")} />
    <RemoteState {...pending} retry={pending.reload} /><ActionNotice {...action} />
    <AdminTable rows={pending.data ?? []} columns={columns} searchText={(row) => `${row.organization_id} ${row.submitted_by_user_id} ${row.status}`} onOpen={(row) => void openApplication(row)} empty={t("No issuer applications awaiting review.")} />
    {selected && <AdminDialog title={t("Review issuer application")} subtitle={`${selected.organization_id} · ${selected.status}`} onClose={() => setSelected(null)} footer={<><button className="adm-btn" onClick={() => setSelected(null)}>{t("Close")}</button><button className="adm-btn" disabled={action.busy || !reason.trim()} onClick={() => void decide(false)}>{t("Reject")}</button><button className="adm-btn adm-btn-primary" disabled={action.busy || !reason.trim()} onClick={() => void decide(true)}>{t("Approve")}</button></>}>
      <dl className="adm-detail-list"><dt>{t("Application ID")}</dt><dd>{selected.id}</dd><dt>{t("Organization ID")}</dt><dd>{selected.organization_id}</dd><dt>{t("Submitted by")}</dt><dd>{selected.submitted_by_user_id}</dd><dt>{t("Status")}</dt><dd>{selected.status}</dd><dt>{t("Submitted at")}</dt><dd>{selected.submitted_at ? new Date(selected.submitted_at).toLocaleString() : "—"}</dd></dl>
      <h3>{t("Submitted evidence")}</h3>
      {evidenceLoading ? <p>{t("Loading evidence…")}</p> : evidence.length ? <ul>{evidence.map((item) => <li key={item.id}><strong>{item.evidence_type}</strong> · {item.original_filename} · {item.content_type} · {Number(item.byte_size).toLocaleString()} bytes <button type="button" className="adm-btn" onClick={() => void openEvidence(item.media_asset_id)}>{t("Open file")}</button></li>)}</ul> : <p className="adm-muted">{t("No evidence files were attached.")}</p>}
      {evidenceError && <p className="adm-error" role="alert">{evidenceError}</p>}
      <label className="adm-muted">{t("Decision reason")}<textarea className="adm-review-note" maxLength={10000} value={reason} onChange={(event) => setReason(event.target.value)} /></label>
    </AdminDialog>}
  </section></AppShell>
}
