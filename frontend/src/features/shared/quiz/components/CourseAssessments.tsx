import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useState } from "react"
import { useAction, useRemote } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { quizApi } from "../api/quizApi"
import { AssessmentEditor } from "./AssessmentEditor"

export function CourseAssessments({ versionId, editable, onChanged }: { versionId: string; owners?: unknown[]; editable: boolean; onChanged?: () => void }) {
  useUiLocale()
  const [title, setTitle] = useState("")
  const [passPercent, setPassPercent] = useState(70)
  const [maxAttempts, setMaxAttempts] = useState<number | null>(3)
  const [requiredLessonPercent, setRequiredLessonPercent] = useState(100)
  const [questionVersionId, setQuestionVersionId] = useState("")
  const [assignmentId, setAssignmentId] = useState("")
  const [assessmentMode, setAssessmentMode] = useState<"QUIZ" | "ASSIGNMENT">("QUIZ")
  const assessments = useRemote(useCallback(() => quizApi.assessments(versionId), [versionId]))
  const questions = useRemote(useCallback(() => quizApi.questions(), []))
  const assignments = useRemote(useCallback(() => quizApi.assignments(versionId), [versionId]))
  const action = useAction(assessments.reload)
  const draft = assessments.data?.find((item) => item.status === "DRAFT")

  return <section className="sporg-card">
    <div className="sporg-toolbar"><div><h2>{tr("Final assessment")}</h2><p>{tr("Create and manage the course-version outcome assessment. A published version is retained as history.")}</p></div></div>
    <RemoteState {...assessments} retry={assessments.reload} />
    {assessments.data?.map((assessment) => <AssessmentEditor key={assessment.id} assessment={assessment} editable={editable} onChanged={() => { assessments.reload(); onChanged?.() }} />)}
    {editable && !draft && <form className="sporg-form" onSubmit={(event) => {
      event.preventDefault()
      void action.run(async () => {
        const result = await quizApi.createAssessment(versionId, { title, passPercent, maxAttempts, requiresLessonPercent: requiredLessonPercent })
        if (assessmentMode === "QUIZ" && questionVersionId) await quizApi.attach(result.id, questionVersionId, 1, 1)
        if (assessmentMode === "ASSIGNMENT" && assignmentId) await quizApi.attachAssignment(result.id, assignmentId, 1)
        setTitle(""); setQuestionVersionId(""); setAssignmentId("")
        assessments.reload()
      }, tr("Assessment draft created."))
    }}>
      <h3>{tr("Create assessment draft")}</h3>
      <Input label={tr("Title")} required maxLength={200} value={title} onChange={(event) => setTitle(event.target.value)} />
      <label>{tr("Final assessment type")}<select value={assessmentMode} onChange={(event) => { setAssessmentMode(event.target.value as "QUIZ" | "ASSIGNMENT"); setQuestionVersionId(""); setAssignmentId("") }}>
        <option value="QUIZ">{tr("Quiz")}</option><option value="ASSIGNMENT">{tr("Written assignment from a lesson")}</option>
      </select></label>
      <div className="sporg-fields">
        <Input label={tr("Pass score (%)")} type="number" min={0} max={100} value={passPercent} onChange={(event) => setPassPercent(Number(event.target.value))} />
        <Input label={tr("Maximum attempts (blank is unlimited)")} type="number" min={1} max={1000} value={maxAttempts ?? ""} onChange={(event) => setMaxAttempts(event.target.value === "" ? null : Number(event.target.value))} />
        <Input label={tr("Required lesson completion (%)")} type="number" min={0} max={100} value={requiredLessonPercent} onChange={(event) => setRequiredLessonPercent(Number(event.target.value))} />
      </div>
      {assessmentMode === "QUIZ" ? <>
        <RemoteState {...questions} retry={questions.reload} />
        <label>{tr("Initial quiz question (optional)")}<select value={questionVersionId} onChange={(event) => setQuestionVersionId(event.target.value)}>
          <option value="">{tr("Add questions after creating the draft")}</option>
          {questions.data?.map((question) => <option key={question.version_id} value={question.version_id}>{question.stem}</option>)}
        </select></label>
      </> : <>
        <RemoteState {...assignments} retry={assignments.reload} />
        <label>{tr("Lesson assignment to use as final assessment")}<select required value={assignmentId} onChange={(event) => setAssignmentId(event.target.value)}>
          <option value="">{tr("Choose a written assignment")}</option>
          {assignments.data?.map((assignment) => <option key={assignment.id} value={assignment.id}>{assignment.title}</option>)}
        </select></label>
        {assignments.data?.length === 0 && <p role="status">{tr("Create a written assignment in a lesson before configuring this final assessment.")}</p>}
      </>}
      <ActionNotice {...action} />
      <Button type="submit" disabled={action.busy || !title.trim() || (assessmentMode === "ASSIGNMENT" && !assignmentId)}>{tr("Create assessment draft")}</Button>
    </form>}
    {!editable && <p>{tr("This course version is read-only. Create or edit assessment drafts in an editable version.")}</p>}
  </section>
}
