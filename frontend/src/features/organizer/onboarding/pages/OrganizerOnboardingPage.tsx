import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useEffect, useMemo, useState } from "react"
import { EvidenceManager } from "../../../shared/organization/components/EvidenceManager"
import { OrganizationReviewDialog } from "../../../shared/organization/components/OrganizationReviewDialog"
import BrandLogo from "@/components/ui/BrandLogo"
import Button from "@/components/ui/Button"
import ThemeSwitcher from "@/components/ui/ThemeSwitcher"
import LanguageSwitcher from "@/components/ui/LanguageSwitcher"
import { useNavigate } from "react-router-dom"
import { ApplicationHistory } from "../../../shared/organization/components/ApplicationHistory"
import { OrganizationApplicationFields } from "../../../shared/organization/components/OrganizationApplicationFields"
import { useOrganizationApplication } from "../../../shared/organization/hooks/useOrganizationApplication"
import { governanceApi } from "../../../shared/organization/api/governanceApi"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import type { EvidenceDocument } from "../../../shared/organization/types/governance.types"
import type { MediaItem } from "@/features/shared/media/types/media.types"
import { validateApplication } from "../../../shared/organization/validation/organizationApplication"
import "../../../shared/organization/styles/organizer.css"

export default function OrganizerOnboardingPage() {
  useUiLocale()

  const navigate = useNavigate()
  const {
    owned,
    form,
    dirty,
    busy,
    attachmentsBusy,
    setAttachmentsBusy,
    error,
    submitError,
    fieldErrors,
    review,
    setReview,
    loading,
    contextError,
    refresh,
    changeField,
    save,
    submit,
  } = useOrganizationApplication()
  const [evidence, setEvidence] = useState<EvidenceDocument[]>([])
  const [files, setFiles] = useState<MediaItem[]>([])
  const [syncing, setSyncing] = useState(false)
  const [syncError, setSyncError] = useState("")
  const [revision, setRevision] = useState(0)
  const reloadEvidence = useCallback(async () => {
    if (!owned?.id || !owned.currentRevisionId) {
      setEvidence([])
      setFiles([])
      return false
    }
    setSyncing(true)
    setSyncError("")
    try {
      const [docs, uploaded] = await Promise.all([
        governanceApi.evidence(owned.id, owned.currentRevisionId),
        mediaApi.list("ORGANIZATION", owned.id),
      ])
      setEvidence(docs.filter((doc) => doc.purpose === "VERIFICATION"))
      setFiles(uploaded)
      return true
    } catch (cause) {
      setSyncError(cause instanceof Error ? cause.message : "Unable to refresh evidence.")
      return false
    } finally {
      setSyncing(false)
    }
  }, [owned?.id, owned?.currentRevisionId])
  useEffect(() => {
    void reloadEvidence()
  }, [reloadEvidence, revision])
  const activeIds = useMemo(() => new Set(files.map((file) => file.id)), [files])
  const activeEvidence = useMemo(
    () =>
      evidence.filter(
        (doc) =>
          activeIds.has(doc.mediaId) &&
          doc.status === "ATTACHED",
      ),
    [evidence, activeIds],
  )
  const imageIds = new Set(
    activeEvidence
      .filter(
        (doc) =>
          doc.kind === "COMPANY_IMAGE" &&
          files.some(
            (file) =>
              file.id === doc.mediaId &&
              ["image/jpeg", "image/png", "image/webp"].includes(file.mimeType),
          ),
      )
      .map((doc) => files.find((file) => file.id === doc.mediaId)?.sha256)
      .filter((hash): hash is string => Boolean(hash)),
  )
  const detailsReady =
    Object.keys(validateApplication(form)).length === 0 && Boolean(owned?.id) && !dirty
  const checks = [
    {
      label: tr("Organization details saved"),
      ok: detailsReady,
      hint: tr("Save the required organization fields."),
    },
    {
      label: tr("Company images"),
      ok: imageIds.size >= 3,
      hint: tr("{count}/3 distinct company image files", { count: imageIds.size }),
    },
  ]
  const completed = checks.filter((check) => check.ok).length
  const percentage = Math.round((completed / checks.length) * 100)
  const canReview =
    percentage === 100 &&
    owned?.status === "DRAFT" &&
    !busy &&
    !attachmentsBusy &&
    !syncing &&
    !syncError
  const openReview = async () => {
    if (!canReview) return
    const ok = await reloadEvidence()
    if (ok) setReview(true)
  }
  // The backend remains authoritative. The refreshed evidence is rechecked before allowing submission.
  const confirmed = checks.every((check) => check.ok) && !syncError
  return (
    <div className="sporg-shell">
      <header className="sporg-shell-header">
        <BrandLogo to="/organizer" />
        <LanguageSwitcher />
        <ThemeSwitcher compact />
      </header>
      <main className="sporg sporg-onboarding">
        <header className="sporg-heading">
          <p className="sporg-eyebrow">{tr("Organization application")}</p>
          <h1>
            {["REJECTED", "NEEDS_INFORMATION"].includes(owned?.status ?? "")
              ? tr("Prepare your next submission")
              : tr("Build your organization")}
          </h1>
          <p>
            {tr(
              "Save a draft anytime. Complete the requirements to review and submit for verification.",
            )}
          </p>
        </header>
        {loading ? (
          <p role="status">{tr("Loading application…")}</p>
        ) : contextError ? (
          <div className="sporg-alert" role="alert">
            {contextError}
            <Button onClick={() => void refresh()}>{tr("Retry")}</Button>
          </div>
        ) : (
          <>
            <section
              className="sporg-card sporg-progress"
              aria-label={tr("Application completeness")}
            >
              <div className="sporg-progress-heading">
                <div>
                  <strong>{tr("Application completeness")}</strong>
                  <p>
                    {tr(
                      "This checklist is preliminary. The server validates evidence contents and expiry at submission.",
                    )}
                  </p>
                </div>
                <strong>{percentage}%</strong>
              </div>
              <div
                className="sporg-progress-track"
                role="progressbar"
                aria-valuenow={percentage}
                aria-valuemin={0}
                aria-valuemax={100}
                aria-label={tr("Application completeness")}
              >
                <div style={{ width: `${percentage}%` }} />
              </div>
              <div className="sporg-checklist">
                {checks.map((check) => (
                  <div key={check.label} className="sporg-check-item">
                    <span aria-hidden="true">{check.ok ? "✓" : "○"}</span>
                    <div>
                      <strong>{check.label}</strong>
                      <small>{check.ok ? tr("Complete") : check.hint}</small>
                    </div>
                  </div>
                ))}
              </div>
              {syncError && (
                <p role="alert" className="sporg-alert">
                  {syncError}{" "}
                  <Button variant="outline" onClick={() => void reloadEvidence()}>
                    {tr("Retry")}
                  </Button>
                </p>
              )}
            </section>
            <div className="sporg-grid sporg-onboarding-grid">
              <section className="sporg-card">
                <h2>{tr("1. Organization details")}</h2>
                {owned?.reviewReason && (
                  <p className="sporg-alert">
                    {tr("Previous review:")}
                    {owned.reviewReason}
                  </p>
                )}
                {error && (
                  <div role="alert" className="sporg-alert">
                    {error}
                    <Button
                      variant="outline"
                      disabled={busy || attachmentsBusy}
                      onClick={() => void refresh()}
                    >
                      {tr("Reload application")}
                    </Button>
                  </div>
                )}
                <form className="sporg-form" onSubmit={(e) => void save(e)}>
                  <OrganizationApplicationFields
                    form={form}
                    fieldErrors={fieldErrors}
                    disabled={busy || attachmentsBusy}
                    onChange={changeField}
                  />
                  <Button type="submit" disabled={busy || attachmentsBusy}>
                    {busy
                      ? tr("Saving…")
                      : ["REJECTED", "NEEDS_INFORMATION"].includes(owned?.status ?? "")
                        ? tr("Open and save new draft")
                        : tr("Save draft")}
                  </Button>
                </form>
              </section>
              <section className="sporg-card" id="organization-supporting-documents">
                <h2>{tr("2. Supporting documents")}</h2>
                {owned?.status === "DRAFT" ? (
                  <EvidenceManager
                    organizationId={owned.id}
                    revisionId={owned.currentRevisionId}
                    editable
                    onBusyChange={setAttachmentsBusy}
                    onChanged={() => setRevision((value) => value + 1)}
                  />
                ) : (
                  <p>{tr("Save a draft first to upload supporting documents.")}</p>
                )}
              </section>
            </div>
            <section className="sporg-card sporg-onboarding-actions">
              <div>
                <h2>{tr("Ready for verification?")}</h2>
                <p>
                  {percentage === 100
                    ? tr(
                        "All required items are present. Review your saved application before submitting.",
                      )
                    : `${checks.length - completed} requirement(s) remaining. You can save a draft and return later.`}
                </p>
              </div>
              <Button disabled={!canReview} onClick={() => void openReview()}>
                {tr("Review & submit")}
              </Button>
            </section>
            {owned && (
              <div className="sporg-onboarding-history">
                <ApplicationHistory organizationId={owned.id} refreshKey={owned.updatedAt} />
              </div>
            )}
          </>
        )}
        <div className="sporg-actions">
          <Button variant="ghost" onClick={() => navigate("/organizer")}>
            {tr("Workspace")}
          </Button>
        </div>
      </main>
      {review && owned && confirmed && (
        <OrganizationReviewDialog
          organization={owned}
          evidence={activeEvidence}
          files={files}
          busy={busy || attachmentsBusy || syncing}
          submitting={busy}
          error={submitError}
          onClose={() => {
            if (!busy) setReview(false)
          }}
          onSubmit={() => void submit()}
        />
      )}
    </div>
  )
}
