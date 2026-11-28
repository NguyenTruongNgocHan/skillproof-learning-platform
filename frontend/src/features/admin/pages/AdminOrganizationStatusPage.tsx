import { useEffect, useState } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import AppShell from "@/layouts/AppShell"
import AdminPageHeader from "../components/AdminPageHeader"
import AdminTable, { type Column } from "../components/AdminTable"
import AdminDialog from "../components/AdminDialog"
import AdminStatusBadge from "../components/AdminStatusBadge"
import "../styles/admin-console.css"

type OrganizationRow = { id: string; organization_id: string; status: string; display_name: string | null; legal_name: string | null; country_code: string | null; industry: string | null; owner_name: string; owner_email: string; active_members: number; updated_at: string }
export default function AdminOrganizationStatusPage() {
  useUiLocale()
  const [rows, setRows] = useState<OrganizationRow[]>([])
  const [selected, setSelected] = useState<OrganizationRow | null>(null)
  const [reason, setReason] = useState("")
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState("")
  const [refresh, setRefresh] = useState(0)
  useEffect(() => {
    let active = true
    setLoading(true); setError("")
    apiClient.get<OrganizationRow[]>("/admin/organizations/governance")
      .then((result) => { if (active) setRows(result.map((row) => ({ ...row, id: row.organization_id }))) })
      .catch((cause) => { if (active) setError(cause instanceof Error ? cause.message : tr("Could not load organizations")) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [refresh])
  async function changeStatus() {
    if (!selected || !reason.trim() || busy) return
    setBusy(true); setError("")
    try {
      const suspended = selected.status === "APPROVED"
      await apiClient.post(`/admin/organizations/${encodeURIComponent(selected.organization_id)}/${suspended ? "suspend" : "restore"}`, { reason: reason.trim() })
      setSelected(null); setReason(""); setRefresh((value) => value + 1)
    } catch (cause) { setError(cause instanceof Error ? cause.message : tr("Could not update organization status")) }
    finally { setBusy(false) }
  }
  const columns: Column<OrganizationRow>[] = [
    { key: "display_name", label: "Organization", render: (row) => <><span className="adm-primary-cell">{row.display_name ?? tr("No approved profile")}</span><span className="adm-secondary-cell">{row.legal_name ?? "—"}</span></>, sortValue: (row) => row.display_name ?? "" },
    { key: "owner_email", label: "Owner", render: (row) => <><span>{row.owner_name}</span><span className="adm-secondary-cell">{row.owner_email}</span></> },
    { key: "status", label: "Status", render: (row) => <AdminStatusBadge value={row.status} /> },
    { key: "active_members", label: "Members", render: (row) => String(row.active_members) },
    { key: "industry", label: "Industry", render: (row) => row.industry ?? "—" },
  ]
  return <AppShell><section className="adm-page">
    <AdminPageHeader eyebrow={tr("Organization governance")} title={tr("Organization governance")} description={tr("Review organization status and suspend or restore access with an auditable reason.")} actions={<button className="adm-btn" onClick={() => setRefresh((value) => value + 1)}>{tr("Refresh")}</button>} />
    {error && <p role="alert" className="adm-error">{error}</p>}
    {loading ? <p className="adm-muted">{tr("Loading organizations…")}</p> : <AdminTable rows={rows} columns={columns} searchText={(row) => `${row.display_name ?? ""} ${row.legal_name ?? ""} ${row.owner_email}`} onOpen={(row) => { setSelected(row); setReason("") }} empty={tr("No organizations found.")} />}
    {selected && <AdminDialog title={selected.display_name ?? selected.organization_id} subtitle={`${selected.owner_name} · ${selected.owner_email}`} onClose={() => !busy && setSelected(null)} footer={<><button className="adm-btn" disabled={busy} onClick={() => setSelected(null)}>{tr("Cancel")}</button><button className="adm-btn adm-btn-primary" disabled={busy || !reason.trim() || !["APPROVED", "SUSPENDED"].includes(selected.status)} onClick={() => void changeStatus()}>{selected.status === "APPROVED" ? tr("Suspend organization") : tr("Restore organization")}</button></>}>
      <p>{tr("Current status")}: <AdminStatusBadge value={selected.status} /></p>
      {!['APPROVED', 'SUSPENDED'].includes(selected.status) && <p className="adm-muted">{tr("Only approved organizations can be suspended; suspended organizations can be restored after review.")}</p>}
      <label className="adm-field">{tr("Reason (required for audit)")}<textarea required maxLength={10000} value={reason} onChange={(event) => setReason(event.target.value)} /></label>
    </AdminDialog>}
  </section></AppShell>
}
