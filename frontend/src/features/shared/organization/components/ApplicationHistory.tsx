import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { RevisionEvidencePanel } from "./RevisionEvidencePanel"
import { organizationApi } from "@/features/shared/organization/api/organizationApi"
import type { ApplicationRevision } from "@/features/shared/organization/types/organization.types"
import Button from "@/components/ui/Button"
import { useEffect, useState } from "react"
export function ApplicationHistory({
  organizationId,
  admin = false,
  documentsVisible = true,
  refreshKey,
}: {
  organizationId: string
  admin?: boolean
  documentsVisible?: boolean
  refreshKey?: string
}) {
  useUiLocale()

  const [expanded, setExpanded] = useState<string[]>([])
  const [rows, setRows] = useState<ApplicationRevision[]>([])
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(true)
  const [retry, setRetry] = useState(0)
  useEffect(() => {
    let active = true
    setRows([])
    setLoading(true)
    setError("")
    const request = admin
      ? import("@/features/admin/api/adminOrganizationApi").then((m) =>
          m.adminOrganizationApi.revisions(organizationId),
        )
      : organizationApi.applicationRevisions(organizationId)
    request
      .then((r) => {
        if (active) setRows([...r].sort((a, b) => b.revisionNo - a.revisionNo))
      })
      .catch((e) => {
        if (active) setError(e.message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [organizationId, admin, retry, refreshKey])
  return (
    <section className="sporg-card">
      <h2>{tr("Submission history")}</h2>
      {loading ? (
        <p role="status">{tr("Loading history…")}</p>
      ) : error ? (
        <p role="alert">
          {error}
          <Button variant="outline" onClick={() => setRetry((x) => x + 1)}>
            {tr("Retry history")}
          </Button>
        </p>
      ) : !rows.length ? (
        <p>{tr("No application has been submitted yet.")}</p>
      ) : (
        rows.map((r) => (
          <details
            key={r.id}
            onToggle={(event) => {
              if (event.currentTarget.open)
                setExpanded((ids) => (ids.includes(r.id) ? ids : [...ids, r.id]))
            }}
          >
            <summary>
              {tr("Revision")}
              {r.revisionNo} · {r.status} · {new Date(r.submittedAt).toLocaleDateString()}
            </summary>
            <dl>
              <dt>{tr("Legal name")}</dt>
              <dd>{r.legalName}</dd>
              <dt>{tr("Public name")}</dt>
              <dd>{r.displayName}</dd>
              <dt>{tr("Industry / country")}</dt>
              <dd>
                {r.industry} / {r.country}
              </dd>
              <dt>{tr("Website")}</dt>
              <dd>{r.website || "—"}</dd>
              <dt>{tr("Registration")}</dt>
              <dd>{r.registrationNumber || "—"}</dd>
              <dt>{tr("Contact")}</dt>
              <dd>
                {r.contactName} · {r.contactEmail} · {r.contactPhone || "—"}
              </dd>
              <dt>{tr("Decision")}</dt>
              <dd>
                {r.reviewReason || tr("No review reason")}
                {r.reviewedAt && ` · ${new Date(r.reviewedAt).toLocaleString()}`}
              </dd>
            </dl>
            {documentsVisible && expanded.includes(r.id) && (
              <RevisionEvidencePanel revisionId={r.id} organizationId={organizationId} />
            )}
          </details>
        ))
      )}
    </section>
  )
}
