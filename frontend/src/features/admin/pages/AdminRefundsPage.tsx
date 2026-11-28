import { useCallback, useState } from "react"
import AppShell from "@/layouts/AppShell"
import { apiClient } from "@/api/client/apiClient"
import { useRemote, useAction } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import AdminPageHeader from "../components/AdminPageHeader"
import AdminTable, { type Column } from "../components/AdminTable"
import AdminDialog from "../components/AdminDialog"
import AdminStatusBadge from "../components/AdminStatusBadge"
import { date, t as tr, useLocale as useUiLocale } from "@/locales/index"
import "../styles/admin-console.css"

type Refund = {
  id: string
  payment_transaction_id: string
  provider_refund_id: string | null
  amount_minor: number
  status: string
  review_status: string
  requested_by_user_id: string
  reviewed_by_user_id: string | null
  review_reason: string | null
  submission_status: string
  reason: string
  requested_at: string
  reviewed_at: string | null
  settled_at: string | null
  last_error: string | null
  provider: string
  provider_reference: string | null
  learner_id: string
  order_amount_minor: number
}

const columns: Column<Refund>[] = [
  { key: "learner", label: "Learner", render: (row) => <><span className="adm-primary-cell">{row.learner_id}</span><small className="adm-secondary-cell">{tr("Requested by")}: {row.requested_by_user_id}</small></>, sortValue: (row) => row.learner_id },
  { key: "amount", label: "Requested / total", render: (row) => `${Number(row.amount_minor).toLocaleString("vi-VN")} / ${Number(row.order_amount_minor).toLocaleString("vi-VN")} VND`, sortValue: (row) => Number(row.amount_minor) },
  { key: "reason", label: "Reason", render: (row) => <span className="adm-secondary-cell" title={row.reason}>{row.reason}</span> },
  { key: "review", label: "Review", render: (row) => <AdminStatusBadge value={row.review_status} /> },
  { key: "provider", label: "Provider", render: (row) => <><span>{row.provider} · {row.submission_status}</span><small className="adm-secondary-cell">{row.provider_refund_id ?? row.last_error ?? "—"}</small></> },
  { key: "created", label: "Requested", render: (row) => date(row.requested_at), sortValue: (row) => row.requested_at },
]

export default function AdminRefundsPage() {
  useUiLocale()
  const refunds = useRemote(useCallback(() => apiClient.get<Refund[]>("/admin/payment-refunds"), []))
  const action = useAction(refunds.reload)
  const [selected, setSelected] = useState<Refund | null>(null)
  const [amount, setAmount] = useState("")
  const [decisionReason, setDecisionReason] = useState("")
  const rows = refunds.data ?? []
  const pending = rows.filter((row) => row.status === "REQUESTED" && row.review_status === "PENDING")

  function open(row: Refund) {
    setSelected(row)
    setAmount(String(row.amount_minor > 0 ? row.amount_minor : row.order_amount_minor))
    setDecisionReason("")
  }
  async function decide(approved: boolean) {
    if (!selected || decisionReason.trim().length < 5) return
    if (approved) {
      const value = Number(amount)
      if (!Number.isSafeInteger(value) || value < 1 || value > selected.order_amount_minor) return
      if (!window.confirm(tr("Approve a refund of {amount} VND? Full refunds revoke course access only after ZaloPay settlement; partial refunds keep access.", { amount: value.toLocaleString("vi-VN") }))) return
      await action.run(() => apiClient.post(`/admin/payment-refunds/${encodeURIComponent(selected.id)}/approve`, { amountMinor: value, decisionReason: decisionReason.trim() }), tr("Refund approved for provider processing"))
    } else {
      if (!window.confirm(tr("Reject this refund request? The decision and reason will be recorded."))) return
      await action.run(() => apiClient.post(`/admin/payment-refunds/${encodeURIComponent(selected.id)}/reject`, { decisionReason: decisionReason.trim() }), tr("Refund request rejected"))
    }
    setSelected(null)
  }

  return <AppShell><main className="adm-page">
    <AdminPageHeader eyebrow={tr("Commerce operations")} title={tr("Refund review")}
      description={tr("Review learner requests, choose a partial or full amount, and track the provider settlement separately from the review decision.")}
      actions={<span className="adm-pill">{pending.length} {tr("awaiting review")}</span>} />
    <div className="adm-stats">
      <article className="adm-stat"><span className="adm-muted">{tr("Pending review")}</span><strong>{pending.length}</strong><small>{tr("Requests needing an admin decision")}</small></article>
      <article className="adm-stat"><span className="adm-muted">{tr("Provider processing")}</span><strong>{rows.filter((row) => row.review_status === "APPROVED" && row.status === "REQUESTED").length}</strong><small>{tr("Approved and awaiting ZaloPay settlement")}</small></article>
      <article className="adm-stat"><span className="adm-muted">{tr("Completed refunds")}</span><strong>{rows.filter((row) => row.status === "SUCCEEDED").length}</strong><small>{tr("Provider-confirmed refunds")}</small></article>
    </div>
    <ActionNotice {...action} />
    <RemoteState {...refunds} retry={refunds.reload} />
    <AdminTable rows={rows} columns={columns} searchText={(row) => `${row.id} ${row.learner_id} ${row.payment_transaction_id} ${row.reason} ${row.review_status} ${row.status}`} onOpen={open} empty={tr("No refund requests have been recorded.")} filters={[{ key: "review", label: tr("Review status"), value: (row) => row.review_status }, { key: "provider", label: tr("Provider status"), value: (row) => row.submission_status }]} />
    {selected && <AdminDialog title={tr("Review refund request")} subtitle={`${selected.provider} · ${selected.id}`} onClose={() => setSelected(null)} footer={<><button className="adm-btn" onClick={() => setSelected(null)}>{tr("Cancel")}</button>{selected.status === "REQUESTED" && selected.review_status === "PENDING" && <><button className="adm-btn" disabled={action.busy || decisionReason.trim().length < 5} onClick={() => void decide(false)}>{tr("Reject request")}</button><button className="adm-btn adm-btn-primary" disabled={action.busy || decisionReason.trim().length < 5 || !Number.isSafeInteger(Number(amount)) || Number(amount) < 1 || Number(amount) > selected.order_amount_minor} onClick={() => void decide(true)}>{tr("Approve refund")}</button></>}</>}>
      <dl className="adm-detail-list"><dt>{tr("Learner account")}</dt><dd>{selected.learner_id}</dd><dt>{tr("Payment transaction")}</dt><dd>{selected.payment_transaction_id}</dd><dt>{tr("Provider reference")}</dt><dd>{selected.provider_reference ?? "—"}</dd><dt>{tr("Original order total")}</dt><dd>{Number(selected.order_amount_minor).toLocaleString("vi-VN")} VND</dd><dt>{tr("Learner reason")}</dt><dd>{selected.reason}</dd><dt>{tr("Refund processing")}</dt><dd>{selected.status} · {selected.submission_status}</dd>{selected.review_reason && <><dt>{tr("Previous decision reason")}</dt><dd>{selected.review_reason}</dd></>}</dl>
      {selected.status === "REQUESTED" && selected.review_status === "PENDING" && <div className="adm-detail-panel"><label className="adm-form-label">{tr("Refund amount (VND; partial or full)")}<input className="adm-field" type="number" min="1" max={selected.order_amount_minor} step="1" value={amount} onChange={(event) => setAmount(event.target.value)} /></label><small className="adm-muted">{tr("Maximum available order amount")}: {Number(selected.order_amount_minor).toLocaleString("vi-VN")} VND</small><label className="adm-form-label">{tr("Decision reason (required)")}<textarea className="adm-review-note" minLength={5} maxLength={1000} value={decisionReason} onChange={(event) => setDecisionReason(event.target.value)} /></label></div>}
    </AdminDialog>}
  </main></AppShell>
}
