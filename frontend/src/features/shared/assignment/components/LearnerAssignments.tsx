import { useCallback } from "react"
import { useT, date } from "@/locales/index"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { assignmentApi } from "../api/assignmentApi"

type SubmissionHistoryRow = Record<string, unknown>

export default function LearnerAssignments({ enrollmentId }: { enrollmentId: string }) {
  const t = useT()
  const history = useRemote(useCallback(() => assignmentApi.history(enrollmentId), [enrollmentId]))
  const rows = history.data as unknown as SubmissionHistoryRow[] | undefined
  return (
    <section className="learning-player__assessments learning-player__assignments">
      <h2>{t("Assignment history")}</h2>
      <p>{t("The backend exposes assignment submission history and accepts submissions for assignments attached to course lessons. Assignment instructions, rubric details and draft editing still need read/update APIs.")}</p>
      <RemoteState {...history} retry={history.reload} />
      {rows?.length === 0 && <p>{t("No assignment submissions have been recorded for this enrollment.")}</p>}
      {rows?.map((row, index) => {
        const id = String(row.id ?? row.submission_id ?? index)
        const status = String(row.status ?? "UNKNOWN")
        const submittedAt = row.submitted_at == null ? null : String(row.submitted_at)
        const score = row.score_percent == null ? null : Number(row.score_percent)
        const passed = row.passed
        return (
          <article className="learning-player__assignment-card" key={id}>
            <div className="sporg-row"><h3>{String(row.assignment_title ?? t("Assignment"))}</h3><span className="sporg-tag">{status}</span></div>
            <p>{String(row.answer_text ?? t("No text response recorded."))}</p>
            {submittedAt && <small>{t("Submitted")}: {date(submittedAt)}</small>}
            {score !== null && <p>{t("Score")}: {score}%{passed === true ? ` · ${t("Passed")}` : passed === false ? ` · ${t("Not passed")}` : ""}</p>}
            {row.feedback != null && <p>{t("Feedback")}: {String(row.feedback)}</p>}
            {!row.assignment_title && <small>{t("Submission ID")}: {id}</small>}
          </article>
        )
      })}
    </section>
  )
}
