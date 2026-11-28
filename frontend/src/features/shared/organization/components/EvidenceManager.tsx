import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useEffect, useState } from "react"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import type { MediaItem } from "@/features/shared/media/types/media.types"
import { governanceApi } from "../api/governanceApi"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"

const evidenceTypes = ["COMPANY_IMAGE", "LEGAL_IDENTITY", "REPRESENTATIVE", "SUPPORTING_DOCUMENT"] as const

export function EvidenceManager({
  organizationId,
  revisionId,
  purpose = "VERIFICATION",
  editable = false,
  onBusyChange,
  onChanged,
}: {
  organizationId: string
  revisionId?: string | null
  purpose?: "VERIFICATION" | "ISSUER"
  editable?: boolean
  admin?: boolean
  onBusyChange?: (busy: boolean) => void
  onChanged?: () => void
}) {
  useUiLocale()
  const remote = useRemote(
    useCallback(() => revisionId ? governanceApi.evidence(organizationId, revisionId) : Promise.resolve([]), [organizationId, revisionId]),
  )
  const files = useRemote(useCallback(() => mediaApi.list(purpose === "ISSUER" ? "ISSUER" : "ORGANIZATION", organizationId), [organizationId, purpose]))
  const action = useAction()
  const [kind, setKind] = useState<(typeof evidenceTypes)[number]>("COMPANY_IMAGE")
  const [uploading, setUploading] = useState(false)

  useEffect(() => {
    onBusyChange?.(uploading || action.busy)
    return () => onBusyChange?.(false)
  }, [uploading, action.busy, onBusyChange])

  const refresh = () => { remote.reload(); files.reload(); onChanged?.() }
  const currentEvidence = remote.data ?? []
  const currentFiles: MediaItem[] = files.data ?? []

  return (
    <section className="sporg-card">
      <h2>{purpose === "ISSUER" ? tr("Issuer capability evidence") : tr("Verification evidence")}</h2>
      {purpose === "ISSUER" ? (
        <p>{tr("Issuer evidence is attached to an issuer application, which is a separate approval flow.")}</p>
      ) : (
        <>
          <p>{tr("Evidence belongs to this organization revision. Add at least three distinct company images before submitting; legal identity and representative documents are optional supporting evidence.")}</p>
          <label className="sporg-field">
            {tr("Evidence category")}
            <select value={kind} onChange={(event) => setKind(event.target.value as (typeof evidenceTypes)[number])}>
              {evidenceTypes.map((type) => <option key={type} value={type}>{type.replaceAll("_", " ")}</option>)}
            </select>
          </label>
          <MediaPanel
            scope="ORGANIZATION"
            target={organizationId}
            writable={editable && Boolean(revisionId)}
            evidenceType={kind}
            onBusyChange={setUploading}
            onChanged={refresh}
          />
          <RemoteState {...remote} retry={remote.reload} />
          <ActionNotice {...action} />
          {!revisionId && <p role="note">{tr("Save the organization draft before attaching evidence.")}</p>}
          {currentEvidence.length === 0 ? <p>{tr("No evidence is attached to this revision yet.")}</p> : (
            <ul className="sporg-evidence-list">
              {currentEvidence.map((item) => {
                const file = currentFiles.find((candidate) => candidate.id === item.mediaId)
                return <li key={item.id} className="sporg-evidence-row">
                  <div><strong>{item.title}</strong><small>{item.kind} · {item.createdAt ? new Date(item.createdAt).toLocaleString() : tr("attached")}</small></div>
                  {file && <Button variant="outline" onClick={() => void mediaApi.save(file)}>{tr("Download")}</Button>}
                  {editable && revisionId && <Button variant="outline" disabled={action.busy} onClick={() => void action.run(async () => { await governanceApi.removeEvidence(organizationId, revisionId, item.id); refresh() }, tr("Evidence detached."))}>{tr("Remove")}</Button>}
                </li>
              })}
            </ul>
          )}
        </>
      )}
    </section>
  )
}
