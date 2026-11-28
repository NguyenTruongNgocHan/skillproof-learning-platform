import { useCallback, useState } from "react"
import { apiClient } from "@/api/client/apiClient"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { WorkspacePage, Empty } from "@/components/workspace/WorkspacePage"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import { VerificationPanel } from "../../../shared/public/certificates/pages/VerifyPage"
import Button from "@/components/ui/Button"
import { useT, date } from "@/locales/index"
interface Certificate {
  id: string
  credential_id?: string
  serialNumber: string
  programName?: string
  issuerName?: string
  issuedAt: string
  expiresAt: string | null
  status: string
}
export default function MyCertificatesPage() {
  const t = useT()
  const remote = useRemote(useCallback(async () => {
    const rows = await apiClient.get<Record<string, unknown>[]>("/me/certificates")
    return rows.map((row) => ({
      id: String(row.id ?? ""), credential_id: String(row.credential_id ?? row.credentialId ?? ""),
      serialNumber: String(row.credential_id ?? row.credentialId ?? ""),
      programName: String(row.title ?? row.program_name ?? "Course certificate"),
      issuerName: String(row.organization_name ?? ""), issuedAt: String(row.issued_at ?? ""),
      expiresAt: row.expires_at == null ? null : String(row.expires_at),
      status: String(row.status ?? "PENDING"),
    }))
  }, []))
  const [selected, setSelected] = useState<Certificate | null>(null)
  const action = useAction()
  return (
    <WorkspacePage title={t("My certificates")}>
      <RemoteState {...remote} retry={remote.reload} />
      <ActionNotice {...action} />
      <div className="freeze-grid">
        {remote.data?.map((c) => (
          <article className="sporg-card" key={c.id}>
            <h2>{c.programName}</h2>
            <p>{c.issuerName}</p>
            <p>{date(c.issuedAt)}</p>
            <p>{t("Status")}: {c.status}</p>
            <p>{t("Expires")}: {c.expiresAt ? date(c.expiresAt) : t("No expiry")}</p>
            <p>{c.serialNumber}</p>
            <Button variant="outline" onClick={() => setSelected(c)}>
              {t("View certificate")}
            </Button>
          </article>
        ))}
      </div>
      {remote.data?.length === 0 && <Empty title={t("No certificates")} />}
      {selected && (
        <WorkspaceDialog title={selected.programName || t("Course certificate")} close={() => setSelected(null)}>
          <VerificationPanel serial={selected.serialNumber} />
          <div className="sporg-actions">
            <Button
              variant="outline"
              disabled={action.busy}
              onClick={() =>
                void action.run(async () => {
                  const credential = await apiClient.get(
                    `/public/certificates/${encodeURIComponent(selected.credential_id || selected.serialNumber)}`,
                  )
                  const url = URL.createObjectURL(
                    new Blob([JSON.stringify(credential, null, 2)], { type: "application/json" }),
                  )
                  const a = document.createElement("a")
                  a.href = url
                  a.download = `${selected.serialNumber}.json`
                  a.click()
                  setTimeout(() => URL.revokeObjectURL(url), 1000)
                }, t("Credential downloaded"))
              }
            >
              {t("Download credential")}
            </Button>
            <Button
              variant="outline"
              disabled={action.busy}
              onClick={() =>
                void action.run(
                  () =>
                    navigator.clipboard.writeText(
                      `${window.location.origin}/verify/${encodeURIComponent(selected.serialNumber)}`,
                    ),
                  t("Verification link copied"),
                )
              }
            >
              {t("Copy verification link")}
            </Button>
          </div>
          <ActionNotice {...action} />
        </WorkspaceDialog>
      )}
    </WorkspacePage>
  )
}
