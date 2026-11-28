import { useWorkspaceFormSafety } from "@/features/shared/organization/hooks/useWorkspaceFormSafety"
import PageHeader from "@/layouts/PageHeader"
import type { ReactNode } from "react"
import AppShell from "@/layouts/AppShell"
import { useAppShellPageTitle } from "@/layouts/AppShellContext"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useT } from "@/locales/index"
import "@/features/shared/organization/styles/organizer.css"
import "@/styles/freeze.css"
export function WorkspacePage({
  title,
  actions,
  children,
}: {
  title: string
  actions?: ReactNode
  children: ReactNode
}) {
  useT()
  const shellTitle = useAppShellPageTitle()
  const { user } = useAuth()
  const formRoot = useWorkspaceFormSafety()
  const duplicateTitle = shellTitle === title
  const content = (
    <section className="sporg skillproof-app-theme">
      {duplicateTitle ? (
        actions && <div className="platform-page-actions workspace-page-actions">{actions}</div>
      ) : (
        <PageHeader title={title} actions={actions} />
      )}
      <div ref={formRoot} className="sporg-page-flow">
        {children}
      </div>
    </section>
  )
  // Learner discovery pages already use the public learner header. Workspace
  // pages are wrapped by the router; avoid introducing a second role shell.
  return shellTitle !== null || user?.role === "LEARNER" ? content : <AppShell>{content}</AppShell>
}
export function Status({ value }: { value?: string | null }) {
  const t = useT()
  return (
    <span className="freeze-status" data-status={value}>
      {value ? t(value) : "—"}
    </span>
  )
}
export function Empty({ title, action }: { title: string; action?: ReactNode }) {
  return (
    <section className="freeze-empty">
      <p>{title}</p>
      {action}
    </section>
  )
}
export function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="freeze-field">
      <span>{label}</span>
      {children}
    </label>
  )
}
export function Facts({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="freeze-facts">
      {items.map(([label, value]) => (
        <div key={label}>
          <dt>{label}</dt>
          <dd>{value ?? "—"}</dd>
        </div>
      ))}
    </dl>
  )
}
export function Ref({ value }: { value?: string | null }) {
  return value ? <span title={value}>{value.slice(0, 8)}</span> : <>—</>
}
