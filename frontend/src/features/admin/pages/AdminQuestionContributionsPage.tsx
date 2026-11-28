import { useCallback, useState } from "react"
import { WorkspacePage, Empty, Field, Status } from "@/components/workspace/WorkspacePage"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import { useT } from "@/locales/index"
import { questionContributionApi, parseContributionOptions, type ContributionStatus } from "@/features/shared/quiz/api/questionContributionApi"

const statuses: ContributionStatus[] = ["PENDING", "APPROVED", "REJECTED"]
export default function AdminQuestionContributionsPage() {
  const t = useT()
  const [status, setStatus] = useState<ContributionStatus>("PENDING")
  const [skill, setSkill] = useState("")
  const [difficulty, setDifficulty] = useState("")
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState("")
  const [decision, setDecision] = useState<"APPROVED" | "REJECTED">("APPROVED")
  const [reason, setReason] = useState("")
  const queue = useRemote(
    useCallback(
      () => questionContributionApi.queue(status, page),
      [status, page],
    ),
  )
  const selectedRow = queue.data?.find((item) => item.id === selected)
  const action = useAction(() => {
    queue.reload()
  })
  const contribution = selectedRow ? { ...selectedRow, stem: selectedRow.proposed_stem ?? selectedRow.stem, options_json: selectedRow.proposed_options ?? selectedRow.options_json } : null
  return (
    <WorkspacePage title={t("Question contribution review")}>
      <p>{t("Review question content, scope and possible duplicates. Similarity scores are review signals; an administrator decides whether each candidate is a duplicate.")}</p>
      <div className="freeze-grid">
        <Field label={t("Review status")}>
          <select value={status} onChange={(event) => { setStatus(event.target.value as ContributionStatus); setPage(0); setSelected("") }}>
            {statuses.map((value) => <option key={value} value={value}>{t(value)}</option>)}
          </select>
        </Field>
        <Field label={t("Skill ID filter")}><input value={skill} onChange={(event) => { setSkill(event.target.value); setPage(0) }} placeholder={t("Filter locally by skill ID")} /></Field>
        <Field label={t("Difficulty filter")}><input value={difficulty} onChange={(event) => { setDifficulty(event.target.value); setPage(0) }} placeholder={t("Backend queue currently returns pending items only")} /></Field>
      </div>
      <ActionNotice {...action} />
      <RemoteState {...queue} retry={queue.reload} />
      {!queue.loading && queue.data?.length === 0 && <Empty title={t("No contributions in this review queue")} />}
      <div className="freeze-table-wrap">
        <table className="freeze-table">
          <thead><tr><th>{t("Question")}</th><th>{t("Skill")}</th><th>{t("Difficulty")}</th><th>{t("Source")}</th><th>{t("Submitted")}</th><th>{t("Action")}</th></tr></thead>
          <tbody>{queue.data?.map((row) => (
            <tr key={row.id}>
              <td>{row.stem}<small>{row.id}</small></td>
              <td>{Array.isArray(row.skill_ids) ? row.skill_ids.join(", ") : row.skill_ids || row.skill_id || "—"}</td>
              <td>{row.difficulty}</td>
              <td>{t("Question contribution")}</td>
              <td>{row.created_at ? new Date(row.created_at).toLocaleString() : "—"}</td>
              <td><Button variant="outline" onClick={() => { setSelected(row.id); setReason("") }}>{t("Review")}</Button></td>
            </tr>
          ))}</tbody>
        </table>
      </div>
      <div className="sporg-actions">
        <Button variant="outline" disabled={page === 0} onClick={() => setPage((value) => value - 1)}>{t("Previous")}</Button>
        <span>{t("Page {number}", { number: page + 1 })}</span>
        <Button variant="outline" disabled={(queue.data?.length ?? 0) < 20} onClick={() => setPage((value) => value + 1)}>{t("Next")}</Button>
      </div>
      {selected && (
        <section className="sporg-card">
          
          {contribution && <>
            <div className="sporg-row"><h2>{contribution.stem}</h2><Status value={contribution.status} /></div>
            <p>{contribution.skill_id ?? "—"} · {String(contribution.difficulty ?? "—")}</p>
            <ol>{parseContributionOptions(contribution.options_json).map((option, index) => <li key={index}>{option.body}{option.correct ? ` · ${t("Correct answer")}` : ""}</li>)}</ol>
            {contribution.proposed_explanation && <p><strong>{t("Explanation")}</strong> · {contribution.proposed_explanation}</p>}
            {contribution.duplicate_status && <p><strong>{t("Duplicate check")}</strong> · {t(contribution.duplicate_status)}</p>}
            {contribution.duplicate_candidates?.length ? <div className="freeze-table-wrap">
              <table className="freeze-table">
                <thead><tr><th>{t("Existing public question")}</th><th>{t("Similarity")}</th><th>{t("Matching signals")}</th><th>{t("Decision")}</th></tr></thead>
                <tbody>{contribution.duplicate_candidates.map((candidate) => (
                  <tr key={candidate.candidate_id}>
                    <td>{candidate.existing_stem}<small>{candidate.existing_question_id}</small></td>
                    <td>{Math.round(Number(candidate.similarity_score) * 100)}%</td>
                    <td>{t("Difficulty")}: {candidate.difficulty_matches ? t("same") : t("different")}<br />{t("Tags")}: {Array.isArray(candidate.matching_tags) ? candidate.matching_tags.join(", ") : candidate.matching_tags}<br />{t("Keywords")}: {Array.isArray(candidate.matching_keywords) ? candidate.matching_keywords.join(", ") : candidate.matching_keywords}</td>
                    <td>{candidate.decision === "PENDING" ? <div className="sporg-actions">
                      <Button variant="outline" disabled={action.busy || !reason.trim()} onClick={() => void action.run(() => questionContributionApi.decideDuplicate(candidate.candidate_id, "DUPLICATE", reason.trim()), t("Duplicate decision saved."))}>{t("Mark duplicate")}</Button>
                      <Button variant="outline" disabled={action.busy || !reason.trim()} onClick={() => void action.run(() => questionContributionApi.decideDuplicate(candidate.candidate_id, "NOT_DUPLICATE", reason.trim()), t("Duplicate decision saved."))}>{t("Not a duplicate")}</Button>
                    </div> : <>{t(candidate.decision)}{candidate.review_reason && <small>{candidate.review_reason}</small>}</>}</td>
                  </tr>
                ))}</tbody>
              </table>
            </div> : <p>{t("No likely public-pool duplicate was detected.")}</p>}
            {status === "PENDING" && <form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(async () => { await questionContributionApi.decide(selected, { status: decision, reason: reason.trim() }); setSelected("") }, t("Review decision saved.")) }}>
              <Field label={t("Decision")}><select value={decision} onChange={(event) => setDecision(event.target.value as typeof decision)}><option value="APPROVED">{t("APPROVED")}</option><option value="REJECTED">{t("REJECTED")}</option></select></Field>
              <Field label={t("Review reason")}><textarea required maxLength={1000} value={reason} onChange={(event) => setReason(event.target.value)} /></Field>
              <div className="sporg-actions"><Button type="submit" disabled={action.busy || !reason.trim() || (decision === "APPROVED" && Boolean(contribution.duplicate_candidates?.some((candidate) => candidate.decision === "PENDING")))}>{t("Save review decision")}</Button><Button type="button" variant="outline" onClick={() => setSelected("")}>{t("Close")}</Button></div>
              <ActionNotice {...action} />
            </form>}
          </>}
        </section>
      )}
    </WorkspacePage>
  )
}
