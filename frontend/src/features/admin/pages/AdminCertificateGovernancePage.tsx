import { useCallback, useState } from "react"
import { t as tr, useLocale as useUiLocale, useT } from "@/locales/index"
import AppShell from "@/layouts/AppShell"
import AdminPageHeader from "../components/AdminPageHeader"
import AdminTable, { type Column } from "../components/AdminTable"
import AdminStatusBadge from "../components/AdminStatusBadge"
import AdminDialog from "../components/AdminDialog"
import { useRemote, useAction } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { apiClient } from "@/api/client/apiClient"
import "../styles/admin-console.css"

type ChainOperation = { id: string; certificate_id?: string; operation_type?: string; status: string; transaction_hash?: string; last_error?: string; created_at?: string }
type ProgramRequest = { id: string; organization_id?: string; course_version_id?: string; author_user_id?: string; status: string; requested_at?: string; decision_reason?: string }
const chainColumns: Column<ChainOperation>[] = [
  { key: "operation", label: "Operation", render: (row) => <span className="adm-pill">{row.operation_type ?? "—"}</span> },
  { key: "certificate", label: "Certificate", render: (row) => <span className="adm-secondary-cell" title={row.certificate_id}>{row.certificate_id ?? "—"}</span> },
  { key: "status", label: "Status", render: (row) => <AdminStatusBadge value={row.status} /> },
  { key: "transaction", label: "Transaction", render: (row) => <span className="adm-secondary-cell" title={row.transaction_hash}>{row.transaction_hash ?? row.last_error ?? "—"}</span> },
  { key: "created", label: "Created", render: (row) => row.created_at ? new Date(row.created_at).toLocaleString() : "—" },
]
const programColumns: Column<ProgramRequest>[] = [
  { key: "organization", label: "Organization", render: (row) => row.organization_id ?? "—", sortValue: (row) => row.organization_id ?? "" },
  { key: "course", label: "Course version", render: (row) => row.course_version_id ?? "—", sortValue: (row) => row.course_version_id ?? "" },
  { key: "author", label: "Author", render: (row) => row.author_user_id ?? "—", sortValue: (row) => row.author_user_id ?? "" },
  { key: "submitted", label: "Requested", render: (row) => row.requested_at ? new Date(row.requested_at).toLocaleString() : "—" },
  { key: "status", label: "Status", render: (row) => <AdminStatusBadge value={row.status} /> },
]
export default function AdminCertificateGovernancePage() {
  useUiLocale()
  const t = useT()
  const [tab, setTab] = useState<"programs" | "chain">("programs")
  const [selected, setSelected] = useState<ProgramRequest | null>(null)
  const [reason, setReason] = useState("")
  const programs = useRemote(useCallback(() => apiClient.get<ProgramRequest[]>("/admin/certification-programs"), []))
  const chain = useRemote(useCallback(() => apiClient.get<ChainOperation[]>("/admin/certificate-chain-operations"), []))
  const action = useAction(programs.reload)
  async function decide(approved: boolean) {
    if (!selected || !reason.trim()) return
    await action.run(() => apiClient.post(`/admin/certification-programs/${encodeURIComponent(selected.id)}/decision`, { approved, reason: reason.trim() }), t("Certification program decision saved"))
    setSelected(null)
  }
  return <AppShell><section className="adm-page">
    <AdminPageHeader eyebrow={tr("Credential integrity")} title={tr("Certificate governance")} description={tr("Review issuer programs and inspect certificate mint/revoke chain operations.")} />
    <div className="adm-actions"><button className={`adm-btn ${tab === "programs" ? "adm-btn-primary" : ""}`} onClick={() => setTab("programs")}>{t("Program approvals")}</button><button className={`adm-btn ${tab === "chain" ? "adm-btn-primary" : ""}`} onClick={() => setTab("chain")}>{t("Chain operations")}</button></div>
    {tab === "programs" ? <><RemoteState {...programs} retry={programs.reload} /><ActionNotice {...action} /><p className="adm-error" role="note">{t("The backend review queue exposes program IDs and ownership metadata but not the credential template payload. Admins can record a reasoned decision; detailed template inspection requires a program detail API.")}</p><AdminTable rows={programs.data ?? []} columns={programColumns} searchText={(row) => `${row.id} ${row.organization_id ?? ""} ${row.course_version_id ?? ""} ${row.status}`} onOpen={(row) => { setSelected(row); setReason("") }} empty={t("No certification programs awaiting review.")} />
      {selected && <AdminDialog title={t("Review certification program")} subtitle={`${selected.organization_id ?? ""} · ${selected.status}`} onClose={() => setSelected(null)} footer={<><button className="adm-btn" onClick={() => setSelected(null)}>{t("Cancel")}</button><button className="adm-btn" disabled={action.busy || !reason.trim()} onClick={() => void decide(false)}>{t("Reject")}</button><button className="adm-btn adm-btn-primary" disabled={action.busy || !reason.trim()} onClick={() => void decide(true)}>{t("Approve")}</button></>}><dl className="adm-detail-list"><dt>{t("Program ID")}</dt><dd>{selected.id}</dd><dt>{t("Course version")}</dt><dd>{selected.course_version_id ?? "—"}</dd><dt>{t("Author")}</dt><dd>{selected.author_user_id ?? "—"}</dd></dl><label className="adm-muted">{t("Decision reason")}<textarea className="adm-review-note" maxLength={10000} value={reason} onChange={(event) => setReason(event.target.value)} /></label></AdminDialog>}
    </> : <><RemoteState {...chain} retry={chain.reload} /><p className="adm-muted">{t("Certificate lookup by UUID is not exposed to administrators. Public verification is available by credential ID; this queue shows mint and revoke operations managed by the backend.")}</p><AdminTable rows={chain.data ?? []} columns={chainColumns} searchText={(row) => `${row.id} ${row.certificate_id ?? ""} ${row.operation_type ?? ""} ${row.status}`} onOpen={() => undefined} empty={t("No chain operations.")} /></>}
  </section></AppShell>
}
