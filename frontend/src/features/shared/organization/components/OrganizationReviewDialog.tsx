import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useDialogFocus } from "@/hooks/useDialogFocus"
import { useRef, useId } from "react"
import Button from "@/components/ui/Button"
import type { Organization } from "../types/organization.types"
import type { EvidenceDocument } from "../types/governance.types"
import type { MediaItem } from "@/features/shared/media/types/media.types"

export function OrganizationReviewDialog({
  organization,
  evidence,
  files,
  busy,
  submitting = busy,
  error,
  onClose,
  onSubmit,
}: {
  organization: Organization
  evidence: EvidenceDocument[]
  files: MediaItem[]
  busy: boolean
  submitting?: boolean
  error: string
  onClose: () => void
  onSubmit: () => void
}) {
  useUiLocale()

  const dialog = useRef<HTMLElement>(null)
  const titleId = useId()
  useDialogFocus(dialog, true, () => {
    if (!busy) onClose()
  })
  const fileById = new Map(files.map((file) => [file.id, file]))
  return (
    <div
      className="sporg-modal-backdrop"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !busy) onClose()
      }}
    >
      <section
        ref={dialog}
        tabIndex={-1}
        className="sporg-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
      >
        <header className="sporg-modal-header">
          <div>
            <p className="sporg-eyebrow">{tr("Ready to submit")}</p>
            <h2 id={titleId}>{tr("Review your application")}</h2>
          </div>
          <Button variant="ghost" disabled={busy} onClick={onClose}>
            {tr("Close")}
          </Button>
        </header>
        <div className="sporg-modal-body">
          <p>
            {tr(
              "Check the saved information and classified evidence. Submitting locks this revision while it is under review.",
            )}
          </p>
          <h3>{tr("Organization information")}</h3>
          <dl className="sporg-review-details">
            <dt>{tr("Legal name")}</dt>
            <dd>{organization.legalName}</dd>
            <dt>{tr("Display name")}</dt>
            <dd>{organization.displayName}</dd>
            <dt>{tr("Industry / country")}</dt>
            <dd>
              {organization.industry} / {organization.country}
            </dd>
            <dt>{tr("Contact")}</dt>
            <dd>
              {organization.contactName} · {organization.contactEmail}
            </dd>
          </dl>
          <h3>
            {tr("Verification evidence (")}
            {evidence.length})
          </h3>
          <ul className="sporg-modal-evidence">
            {evidence.map((doc) => {
              const file = fileById.get(doc.mediaId)
              return (
                <li key={doc.id}>
                  <span className="sporg-modal-file" title={file?.name ?? doc.title}>
                    {file?.name ?? doc.title}
                  </span>
                  <small>{doc.kind.replaceAll("_", " ")}</small>
                </li>
              )
            })}
          </ul>
          {error && (
            <p className="sporg-review-error" role="alert">
              {error}
            </p>
          )}
        </div>
        <footer className="sporg-modal-footer">
          <Button variant="outline" disabled={busy} onClick={onClose}>
            {tr("Back to editing")}
          </Button>
          <Button disabled={busy} onClick={onSubmit}>
            {submitting ? tr("Submitting…") : tr("Submit for review")}
          </Button>
        </footer>
      </section>
    </div>
  )
}
