import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useEffect, useState } from "react"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import type { Assessment } from "../types/quiz.types"
import { quizApi } from "../api/quizApi"

export function AssessmentEditor({
  assessment, editable: parentEditable, onChanged,
}: {
  onBusyChange?: (busy: boolean) => void
  assessment: Assessment
  owners?: unknown[]
  editable: boolean
  onChanged?: () => void
  refresh?: () => void
}) {
  useUiLocale()
  const editable = parentEditable && assessment.status === "DRAFT"
  const links = useRemote(useCallback(() => quizApi.assessmentQuestions(assessment.id), [assessment.id]))
  const questions = useRemote(useCallback(() => quizApi.questions(), []))
  const action = useAction(() => { links.reload(); onChanged?.() })
  const [questionVersionId, setQuestionVersionId] = useState("")
  const [points, setPoints] = useState(1)
  const [form, setForm] = useState({ title: assessment.title, passPercent: assessment.pass_percent,
    maxAttempts: assessment.max_attempts, requiresLessonPercent: assessment.requires_lesson_percent })
  useEffect(() => { setForm({ title: assessment.title, passPercent: assessment.pass_percent,
    maxAttempts: assessment.max_attempts, requiresLessonPercent: assessment.requires_lesson_percent }) }, [assessment])

  return <section className="sporg-card">
    <h3>{assessment.title} · {assessment.status}</h3>
    <p>{tr("Final assessment is either quiz-based or written-assignment-based. Published assessments are immutable; make changes in a new course version.")}</p>
    <ActionNotice {...action} />
    {editable && <form className="sporg-form" onSubmit={(event) => {
      event.preventDefault()
      void action.run(() => quizApi.editAssessment(assessment.id, form), tr("Assessment settings saved."))
    }}>
      <Input label={tr("Title")} required maxLength={200} value={form.title} onChange={(event) => setForm({ ...form, title: event.target.value })} />
      <div className="sporg-fields">
        <Input label={tr("Pass score (%)")} type="number" min={0} max={100} value={form.passPercent} onChange={(event) => setForm({ ...form, passPercent: Number(event.target.value) })} />
        <Input label={tr("Maximum attempts (blank is unlimited)")} type="number" min={1} max={1000} value={form.maxAttempts ?? ""} onChange={(event) => setForm({ ...form, maxAttempts: event.target.value === "" ? null : Number(event.target.value) })} />
        <Input label={tr("Required lesson completion (%)")} type="number" min={0} max={100} value={form.requiresLessonPercent} onChange={(event) => setForm({ ...form, requiresLessonPercent: Number(event.target.value) })} />
      </div>
      <Button type="submit" disabled={action.busy}>{tr("Save assessment settings")}</Button>
    </form>}

    <h3>{tr("Assessment questions")}</h3>
    <RemoteState {...links} retry={links.reload} />
    {links.data?.map((question) => <div className="sporg-row" key={question.question_version_id}>
      <div><strong>{question.position}. {question.stem}</strong><small>{question.points} {tr("points")}</small></div>
      {editable && <Button variant="outline" disabled={action.busy} onClick={() => void action.run(() => quizApi.detach(assessment.id, question.question_version_id), tr("Question removed."))}>{tr("Remove")}</Button>}
    </div>)}
    {links.data?.length === 0 && <p>{tr("No questions attached yet.")}</p>}
    {editable && assessment.assignment_count === 0 && <>
      <RemoteState {...questions} retry={questions.reload} />
      <form className="sporg-form" onSubmit={(event) => {
        event.preventDefault()
        if (!questionVersionId) return
        void action.run(async () => {
          await quizApi.attach(assessment.id, questionVersionId, (links.data?.length ?? 0) + 1, points)
          setQuestionVersionId("")
          links.reload()
        }, tr("Question attached."))
      }}>
        <label>{tr("Question version")}<select required value={questionVersionId} onChange={(event) => setQuestionVersionId(event.target.value)}>
          <option value="">{tr("Choose a question")}</option>
          {questions.data?.filter((item) => !links.data?.some((link) => link.question_version_id === item.version_id)).map((question) => <option key={question.version_id} value={question.version_id}>{question.stem} · v{question.version_no}</option>)}
        </select></label>
        <Input label={tr("Points")} type="number" min={0.01} max={100000} step="0.01" value={points} onChange={(event) => setPoints(Number(event.target.value))} />
        <Button type="submit" disabled={action.busy || !questionVersionId}>{tr("Attach question")}</Button>
      </form>
      {links.data && links.data.length > 0 && <Button disabled={action.busy} onClick={() => void action.run(async () => { await quizApi.publish(assessment.id); onChanged?.() }, tr("Assessment published."))}>{tr("Publish assessment")}</Button>}
      <Button variant="outline" disabled={action.busy} onClick={() => void action.run(async () => { await quizApi.deleteAssessment(assessment.id); onChanged?.() }, tr("Assessment draft deleted."))}>{tr("Delete draft")}</Button>
    </>}
    {assessment.status === "PUBLISHED" && <p>{tr("This assessment is published and part of the course version history.")}</p>}
  </section>
}
