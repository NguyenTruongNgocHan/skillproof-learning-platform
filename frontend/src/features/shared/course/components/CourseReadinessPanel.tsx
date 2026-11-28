import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback } from "react"
import { workspaceCourseApi } from "../api/workspaceCourseApi"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { courseApi } from "../api/courseApi"
import Button from "@/components/ui/Button"
export function CourseReadinessPanel({
  versionId,
  navigate,
  published,
  canPublish = true,
}: {
  versionId: string
  navigate: (tab: string, targetId?: string) => void
  published: () => void
  canPublish?: boolean
}) {
  useUiLocale()

  const remote = useRemote(useCallback(() => workspaceCourseApi.readiness(versionId), [versionId]))
  const action = useAction(published)
  return (
    <section className="sporg-card">
      <h2>{tr("Publish checklist")}</h2>
      <RemoteState {...remote} retry={remote.reload} />
      <ActionNotice {...action} />
      {remote.data?.issues.map((i) => (
        <button
          className="sporg-checklist-issue"
          key={i.code + i.targetId}
          onClick={() => navigate(i.tab, i.targetId)}
        >
          <strong>{i.code}</strong> {i.message} →
        </button>
      ))}
      {remote.data?.ready && <p className="sporg-success">{tr("Ready to publish")}</p>}
      <div className="sporg-actions">
        <Button variant="outline" onClick={() => navigate("preview")}>
          {tr("Review learner preview")}
        </Button>
        <Button variant="outline" onClick={remote.reload}>
          {tr("Recheck")}
        </Button>
        <Button
          disabled={
            !canPublish || !remote.data?.ready || remote.data.status !== "DRAFT" || action.busy
          }
          onClick={() => {
            if (window.confirm(tr("Publish this immutable version?")))
              void action.run(() => courseApi.publish(versionId), tr("Version published."))
          }}
        >
          {tr("Publish version")}
        </Button>
      </div>
    </section>
  )
}
