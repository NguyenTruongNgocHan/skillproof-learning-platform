import { useCallback, useEffect, useState } from "react"
import { Link, useParams } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import LearnerShell from "@/layouts/LearnerShell"
import Button from "@/components/ui/Button"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import { useAction, useRemote } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { quizApi } from "../../../shared/quiz/api/quizApi"

export default function AttemptPage() {
  useUiLocale()
  const { id = "" } = useParams()
  const remote = useRemote(useCallback(() => quizApi.resume(id), [id]))
  const action = useAction(remote.reload)
  const [answers, setAnswers] = useState<Record<string, string[]>>({})
  const [written, setWritten] = useState("")
  const [mediaIds, setMediaIds] = useState<string[]>([])
  const view = remote.data && "attempt" in remote.data ? remote.data : null
  const attempt = view?.attempt
  useEffect(() => {
    if (!view) return
    setAnswers(Object.fromEntries(view.questions.map((question) => [question.question_version_id, question.selected_option_ids ?? []])))
    setWritten(view.assignments.find((assignment) => assignment.answer_text)?.answer_text ?? "")
  }, [view])

  const editable = attempt?.status === "IN_PROGRESS"
  return <LearnerShell><main className="learner-page learner-page--attempt">
    <Link to="/app/learning" className="profile-back">{tr("← Your courses")}</Link>
    <section className="v7-card">
      <h1>{attempt?.title ?? tr("Assessment attempt")}</h1>
      <p>{tr("Attempt ID")}: <code>{id}</code></p>
      <RemoteState {...remote} retry={remote.reload} />
      <ActionNotice {...action} />
      {attempt && <>
        <p>{tr("Status")}: {attempt.status} · {tr("Pass score")}: {attempt.pass_percent}%</p>
        {attempt.learning_deadline_at && <p>{tr("Learning deadline")}: {new Date(attempt.learning_deadline_at).toLocaleString()}</p>}
        {attempt.certification_deadline_at && <p>{tr("Certification deadline")}: {new Date(attempt.certification_deadline_at).toLocaleString()}</p>}
        {attempt.status !== "IN_PROGRESS" && <div role="status"><strong>{tr("Assessment result")}</strong><p>{attempt.score_percent == null ? tr("Awaiting written assignment grading") : `${attempt.score_percent}% · ${Number(attempt.score_percent) >= attempt.pass_percent ? tr("Passed") : tr("Not passed")}`}</p></div>}
      </>}
      {view && view.questions.length > 0 && <section className="learner-assessment-questions">
        {view.questions.map((question) => <article className="v7-card" key={question.question_version_id}>
          <h2>{question.position}. {question.stem}</h2>
          <p>{question.points} {tr("points")}</p>
          <fieldset disabled={!editable}>
            <legend>{tr("Select your answer")}</legend>
            {question.options.map((option) => <label key={option.id} className="learner-choice">
              <input type="checkbox" checked={(answers[question.question_version_id] ?? []).includes(option.id)} onChange={(event) => setAnswers((current) => {
                const selected = new Set(current[question.question_version_id] ?? [])
                if (event.target.checked) selected.add(option.id); else selected.delete(option.id)
                return { ...current, [question.question_version_id]: [...selected] }
              })} /> {option.body}
            </label>)}
          </fieldset>
          {editable && <Button disabled={action.busy || !(answers[question.question_version_id]?.length)} onClick={() => void action.run(() => quizApi.answer(id, question.question_version_id, answers[question.question_version_id] ?? []), tr("Answer saved."))}>{tr("Save answer")}</Button>}
        </article>)}
        {editable && <Button disabled={action.busy} onClick={() => {
          if (window.confirm(tr("Submit this assessment now? You cannot change answers after submission.")))
            void action.run(() => quizApi.submit(id), tr("Assessment submitted."))
        }}>{tr("Submit assessment")}</Button>}
      </section>}
      {view && view.assignments.map((assignment) => <section className="v7-card" key={assignment.assignment_id}>
        <h2>{assignment.title}</h2><p>{assignment.instructions}</p>
        {assignment.submission_id ? <div role="status"><strong>{tr("Submitted")}</strong><p>{assignment.answer_text}</p><p>{assignment.submission_status} {assignment.score_percent == null ? tr("· Awaiting grade") : `· ${assignment.score_percent}%`}</p>{assignment.feedback && <p>{assignment.feedback}</p>}</div> : editable ? <>
          <label>{tr("Written answer")}<textarea maxLength={100000} value={written} onChange={(event) => setWritten(event.target.value)} /></label>
          <MediaPanel scope="SUBMISSION" writable onUploaded={(item) => setMediaIds((current) => current.includes(item.id) ? current : [...current, item.id])} />
          {mediaIds.length > 0 && <p>{tr("Attached files")}: {mediaIds.length}</p>}
          <Button disabled={action.busy || (!written.trim() && mediaIds.length === 0)} onClick={() => void action.run(() => quizApi.submitWritten(id, assignment.assignment_id, written.trim() || null, mediaIds), tr("Written assessment submitted."))}>{tr("Submit written assessment")}</Button>
        </> : <p>{tr("No written submission was recorded for this attempt.")}</p>}
      </section>)}
    </section>
  </main></LearnerShell>
}
