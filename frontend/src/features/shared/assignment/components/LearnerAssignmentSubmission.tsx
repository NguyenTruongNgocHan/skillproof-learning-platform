import { useState } from "react"
import { useT } from "@/locales/index"
import { assignmentApi } from "../api/assignmentApi"
import { useAction } from "@/hooks/useRemote"
import { ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import MediaPanel from "@/features/shared/media/components/MediaPanel"

export default function LearnerAssignmentSubmission({
  assignmentId,
  enrollmentId,
  onSubmitted,
}: {
  assignmentId: string
  enrollmentId: string
  onSubmitted: () => void
}) {
  const t = useT()
  const [answerText, setAnswerText] = useState("")
  const [mediaAssetIds, setMediaAssetIds] = useState<string[]>([])
  const [uploading, setUploading] = useState(false)
  const action = useAction(onSubmitted)

  return (
    <section className="learning-player__assignment-card">
      <h3>{t("Written assignment")}</h3>
      <p>{t("This assignment is attached to the selected lesson. Assignment instructions and rubric are not returned by the current outline API; confirm the task details with your course author before submitting.")}</p>
      <form
        className="sporg-form"
        onSubmit={(event) => {
          event.preventDefault()
          void action.run(
            () => assignmentApi.prepare(assignmentId, enrollmentId, answerText.trim() || null, null, mediaAssetIds),
            t("Assignment submitted."),
          ).then((success) => {
            if (success) {
              setAnswerText("")
              setMediaAssetIds([])
            }
          })
        }}
      >
        <label>
          {t("Your written answer")}
          <textarea
            value={answerText}
            maxLength={100000}
            rows={6}
            onChange={(event) => setAnswerText(event.target.value)}
          />
        </label>
        <MediaPanel
          scope="SUBMISSION"
          writable
          onBusyChange={setUploading}
          onUploaded={(item) => setMediaAssetIds((current) => current.includes(item.id) ? current : [...current, item.id])}
        />
        <p>{t("Attached files")}: {mediaAssetIds.length}</p>
        <ActionNotice {...action} />
        <Button type="submit" disabled={action.busy || uploading || (!answerText.trim() && mediaAssetIds.length === 0)}>
          {action.busy ? t("Submitting…") : t("Submit assignment")}
        </Button>
      </form>
    </section>
  )
}
