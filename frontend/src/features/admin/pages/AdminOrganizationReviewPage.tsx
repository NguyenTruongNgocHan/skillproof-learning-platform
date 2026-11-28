import { useEffect, useState } from "react"
import { useLocale as useUiLocale, t as tr } from "@/locales/index"
import AppShell from "@/layouts/AppShell"
import { adminOrganizationApi, type OrganizationReviewRow, type OrganizationRevisionEvidence } from "../api/adminOrganizationApi"
import AdminPageHeader from "../components/AdminPageHeader"
import AdminTable, { type Column } from "../components/AdminTable"
import AdminDialog from "../components/AdminDialog"
import AdminStatusBadge from "../components/AdminStatusBadge"
import "../styles/admin-console.css"

const columns: Column<OrganizationReviewRow>[] = [
  { key: "display_name", label: "Organization", render: (row) => <><span className="adm-primary-cell">{row.display_name}</span><span className="adm-secondary-cell">{row.legal_name}</span></>, sortValue: (row) => row.display_name },
  { key: "country_code", label: "Country", render: (row) => String(row.country_code ?? "—") },
  { key: "industry", label: "Industry", render: (row) => String(row.industry ?? "—") },
  { key: "status", label: "Status", render: (row) => <AdminStatusBadge value={String(row.status ?? "PENDING")} /> },
]

export default function AdminOrganizationReviewPage() {
  useUiLocale()
  const [rows, setRows] = useState<OrganizationReviewRow[]>([])
  const [selected, setSelected] = useState<OrganizationReviewRow | null>(null)
  const [evidence, setEvidence] = useState<OrganizationRevisionEvidence[]>([])
  const [evidenceLoading, setEvidenceLoading] = useState(false)
  const [reason, setReason] = useState("")
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState("")
  const [refresh, setRefresh] = useState(0)
  useEffect(() => {
    let active = true
    setLoading(true)
    adminOrganizationApi.pending().then((items) => { if (active) setRows(items) }).catch((e) => { if (active) setError(e instanceof Error ? e.message : "Cannot load review queue") }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [refresh])
  useEffect(() => {
    if (!selected) { setEvidence([]); return }
    let active = true
    setEvidenceLoading(true)
    adminOrganizationApi.evidence(selected.org_id, selected.id)
      .then((items) => { if (active) setEvidence(items) })
      .catch((e) => { if (active) setError(e instanceof Error ? e.message : tr("Cannot load organization evidence")) })
      .finally(() => { if (active) setEvidenceLoading(false) })
    return () => { active = false }
  }, [selected])
  async function decide(approved: boolean) {
    if (!selected || !reason.trim() || busy) return
    setBusy(true)
    try {
      await adminOrganizationApi.review(selected.org_id, selected.id, approved ? "APPROVED" : "REJECTED", reason.trim())
      setSelected(null); setReason(""); setError(""); setRefresh((n) => n + 1)
    } catch (e) { setError(e instanceof Error ? e.message : "Decision failed") }
    finally { setBusy(false) }
  }
  const distinctCompanyImages = new Set(evidence.filter((item) => item.evidence_type === "COMPANY_IMAGE" && item.media_type === "IMAGE" && item.object_status === "AVAILABLE").map((item) => item.checksum_sha256)).size
  const canApprove = Boolean(selected) && !evidenceLoading && evidence.length > 0 && distinctCompanyImages >= 3
  return <AppShell><section className="adm-page">
    <AdminPageHeader eyebrow={tr("Organization governance")} title={tr("Application review")} description={tr("Review the current organization revision and record one decision.")} actions={<button className="adm-btn" onClick={() => setRefresh((n) => n + 1)}>{tr("Refresh queue")}</button>} />
    {error && <div role="alert" className="adm-error">{error}</div>}
    {loading ? <p className="adm-muted">{tr("Loading applications…")}</p> : <AdminTable rows={rows} columns={columns} searchText={(row) => `${row.display_name} ${row.legal_name} ${String(row.country_code ?? "")} ${String(row.industry ?? "")}`} onOpen={setSelected} empty={tr("No applications awaiting review.")} />}
    {selected && <AdminDialog title={selected.display_name} subtitle={`${selected.legal_name} · revision ${selected.revision_no}`} onClose={() => !busy && setSelected(null)} footer={<><button className="adm-btn" disabled={busy || !reason.trim()} onClick={() => void decide(false)}>{tr("Reject")}</button><button className="adm-btn adm-btn-primary" disabled={busy || !reason.trim() || !canApprove} onClick={() => void decide(true)}>{tr("Approve")}</button></>}>
      <dl className="adm-detail-grid"><dt>{tr("Country")}</dt><dd>{String(selected.country_code ?? "—")}</dd><dt>{tr("Industry")}</dt><dd>{String(selected.industry ?? "—")}</dd><dt>{tr("Contact")}</dt><dd>{String(selected.contact_name ?? "—")} · {String(selected.contact_email ?? "—")}</dd><dt>{tr("Website")}</dt><dd>{String(selected.website_url ?? "—")}</dd></dl>
      <section className="adm-review-evidence" aria-labelledby="revision-evidence-title">
        <h3 id="revision-evidence-title">{tr("Current revision evidence")}</h3>
        {!evidenceLoading && <p>{tr("Distinct company images: {count}", { count: distinctCompanyImages })}</p>}
        {evidenceLoading ? <p className="adm-muted">{tr("Loading evidence…")}</p> : evidence.length === 0 ? <p className="adm-muted">{tr("No evidence was attached to this revision.")}</p> : <ul>{evidence.map((item) => <li key={item.evidence_id}>
          <strong>{item.evidence_type}</strong><span>{item.original_filename}</span><small>{item.media_type} · {item.object_status} · {item.checksum_sha256.slice(0, 12)}</small>
        </li>)}</ul>}
      </section>
      {distinctCompanyImages < 3 && !evidenceLoading && <p role="status" className="adm-error">{tr("Approval requires at least three distinct, available company images attached to this revision.")}</p>}
      <label className="adm-field">{tr("Decision reason")}<textarea required maxLength={10000} value={reason} onChange={(event) => setReason(event.target.value)} /></label>
    </AdminDialog>}
  </section></AppShell>
}
