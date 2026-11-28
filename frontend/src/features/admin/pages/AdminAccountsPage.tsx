import { useState } from "react"
import { CalendarClock, ShieldCheck, UserRound, Users, UserX, UserCheck } from "lucide-react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import AppShell from "@/layouts/AppShell"
import { adminApi } from "../api/adminApi"
import type { Account } from "../types/admin.types"
import AdminPageHeader from "../components/AdminPageHeader"
import "../styles/admin-console.css"

export default function AdminAccountsPage() {
  useUiLocale()
  const [accountId, setAccountId] = useState("")
  const [role, setRole] = useState<Account["role"]>("LEARNER")
  const [status, setStatus] = useState<Account["status"]>("ACTIVE")
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState("")
  const [error, setError] = useState("")

  async function update(kind: "role" | "status") {
    const id = accountId.trim()
    if (!id || busy) return
    const label = kind === "role" ? `role to ${role}` : `status to ${status}`
    if (!window.confirm(`Update account ${id} ${label}?`)) return
    setBusy(true)
    setError("")
    setNotice("")
    try {
      if (kind === "role") await adminApi.changeRole(id, role)
      else await adminApi.changeStatus(id, status)
      setNotice(tr("Account update completed."))
    } catch (e) {
      setError(e instanceof Error ? e.message : tr("Account update failed."))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AppShell>
      <section className="adm-page">
        <AdminPageHeader
          eyebrow={tr("Identity & access")}
          title={tr("Accounts")}
          description={tr("Manage platform identity roles and account status.")}
          actions={<span className="adm-pill"><Users size={14} />{tr("Account directory unavailable")}</span>}
        />
        <div className="adm-stats adm-stats-accounts">
          {[
            [Users, tr("Account directory"), tr("Not exposed by current backend")],
            [UserCheck, tr("Role update"), tr("Available by account ID")],
            [UserX, tr("Status update"), tr("Available by account ID")],
            [CalendarClock, tr("List API"), "GET /api/v1/admin/accounts"],
          ].map(([Icon, title, detail], index) => {
            const StatIcon = Icon as typeof Users
            return <div className="adm-stat" key={String(title)}><span className={`adm-stat-icon ${index === 1 ? "adm-icon-good" : index === 2 ? "adm-icon-danger" : ""}`}><StatIcon size={19} /></span><span className="adm-muted">{title as string}</span><strong>{index === 3 ? "—" : tr("Unavailable")}</strong><small className="adm-secondary-cell">{detail as string}</small></div>
          })}
        </div>
        <p className="adm-error" role="status">
          {tr("This backend has no account-list endpoint. The directory is intentionally not queried; account role and status changes remain available when an account UUID is known.")}
        </p>
        {notice && <p className="adm-success" role="status">{notice}</p>}
        {error && <p className="adm-error" role="alert">{error}</p>}
        <section className="adm-panel adm-governance-detail">
          <h2><UserRound size={18} /> {tr("Update an account by UUID")}</h2>
          <p className="adm-muted">{tr("Use the existing admin account APIs. The account directory and search API must be added to browse accounts here.")}</p>
          <label className="adm-form-label" htmlFor="account-uuid">{tr("Account UUID")}</label>
          <input id="account-uuid" className="adm-field" value={accountId} onChange={(e) => setAccountId(e.target.value)} placeholder="00000000-0000-0000-0000-000000000000" />
          <div className="adm-detail-sections">
            <section className="adm-detail-panel">
              <h3><ShieldCheck size={17} /> {tr("Change role")}</h3>
              <select className="adm-field" value={role} onChange={(e) => setRole(e.target.value as Account["role"])}>
                <option value="LEARNER">LEARNER</option><option value="ORGANIZER">ORGANIZER</option><option value="ADMIN">ADMIN</option>
              </select>
              <button className="adm-btn adm-btn-primary" disabled={busy || !accountId.trim()} onClick={() => void update("role")}>{busy ? tr("Saving…") : tr("Update role")}</button>
            </section>
            <section className="adm-detail-panel">
              <h3><UserX size={17} /> {tr("Change status")}</h3>
              <select className="adm-field" value={status} onChange={(e) => setStatus(e.target.value as Account["status"])}>
                <option value="ACTIVE">ACTIVE</option><option value="DISABLED">DISABLED</option>
              </select>
              <button className="adm-btn adm-btn-danger" disabled={busy || !accountId.trim()} onClick={() => void update("status")}>{busy ? tr("Saving…") : tr("Update status")}</button>
            </section>
          </div>
        </section>
      </section>
    </AppShell>
  )
}
