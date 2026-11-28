import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import "@/features/shared/organization/styles/organizer.css"
import "@/features/shared/organization/styles/workspace.css"
import type { Authority } from "@/features/shared/organization/types/organization.types"
import AppShell from "@/layouts/AppShell"
import { useWorkspaceFormSafety } from "../hooks/useWorkspaceFormSafety"
import PageHeader from "@/layouts/PageHeader"
import type { ReactNode } from "react"
export function OrganizerSurface({
  title,
  description,
  authority,
  children,
}: {
  title: string
  description?: string
  authority?: Authority
  children: ReactNode
}) {
  useUiLocale()

  const formRoot = useWorkspaceFormSafety()
  const { grants } = useOrganizationContext()
  return (
    <AppShell>
      <section className="sporg skillproof-app-theme">
        <PageHeader title={title} description={description} />
        {authority && !grants.includes(authority) ? (
          <section className="sporg-card">
            <h2>{tr("Permission required")}</h2>
            <p>
              {tr("Ask your organization manager to grant")}
              {authority.replace(/_/g, " ").toLowerCase()}.
            </p>
          </section>
        ) : (
          <div ref={formRoot} className="sporg-page-flow">
            {children}
          </div>
        )}
      </section>
    </AppShell>
  )
}
