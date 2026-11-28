import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useState } from "react"
import type { ActivityOwner } from "@/features/shared/course/types/course.types"
import { useAction, useRemote } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { assignmentApi } from "../api/assignmentApi"

export function CourseAssignments({ versionId, owners, editable, onChanged }: { versionId: string; courseId: string; owners: ActivityOwner[]; editable: boolean; onChanged?: () => void }) {
  useUiLocale()
  const [title, setTitle] = useState("")
  const [instructions, setInstructions] = useState("")
  const [lessonId, setLessonId] = useState("")
  const [dueAfterDays, setDueAfterDays] = useState("")
  const [maxSubmissions, setMaxSubmissions] = useState(3)
  const [passPercent, setPassPercent] = useState(60)
  const [createdId, setCreatedId] = useState("")
  const assignments = useRemote(useCallback(() => assignmentApi.list(versionId), [versionId]))
  const action = useAction(async () => { await assignments.reload(); onChanged?.() })
  const lessons = owners.filter((owner) => owner.scope === "LESSON")

  return (
    <section className="sporg-card">
      <h2>{tr("Written assignments")}</h2>
      <p>{tr("Create and manage written assignments, set resubmission rules and define grading criteria.")}</p>
      <RemoteState {...assignments} retry={assignments.reload} />
      <div className="sporg-form">{assignments.data?.map((assignment) => <article className="sporg-card" key={assignment.id}>
        <div className="sporg-row sporg-row--between"><strong>{assignment.title}</strong><code>{assignment.id}</code></div>
        <p>{assignment.instructions}</p><p>{tr("Pass score")}: {assignment.passPercent}% · {tr("Maximum submissions")}: {assignment.maxSubmissions}</p>
        <div className="sporg-actions"><Button variant="outline" disabled={!editable || action.busy} onClick={() => { setCreatedId(assignment.id); setTitle(assignment.title); setInstructions(assignment.instructions); setLessonId(assignment.ownerScope === "LESSON" ? assignment.ownerId : ""); setDueAfterDays(assignment.dueAt ?? ""); setMaxSubmissions(assignment.maxSubmissions); setPassPercent(assignment.passPercent) }}>{tr("Edit")}</Button><Button variant="outline" disabled={!editable || action.busy} onClick={() => { if (window.confirm(tr("Delete this assignment? This can be blocked when it is used by an assessment or is the lesson's only content."))) void action.run(() => assignmentApi.remove(assignment.id), tr("Assignment deleted.")) }}>{tr("Delete")}</Button><Button variant="outline" onClick={() => void action.run(async () => { const rows = await assignmentApi.rubric(assignment.id); const text = rows.map((row) => `${row.position}. ${row.title} (${row.weight})`).join("\n") || tr("No rubric criteria yet."); window.alert(text) })}>{tr("View rubric")}</Button></div>
      </article>)}</div>
      {createdId && <p role="status"><strong>{tr("Assignment created")}:</strong> <code>{createdId}</code></p>}
      {editable && (
        <form className="sporg-form" onSubmit={(event) => {
          event.preventDefault()
          void action.run(async () => {
            if (createdId) await assignmentApi.edit(createdId, { title, instructions, dueAfterDays: dueAfterDays ? Number(dueAfterDays) : null, maxSubmissions, passPercent, allowResubmission: true })
            else { const result = await assignmentApi.create(versionId, { title, instructions, lessonId: lessonId || null, dueAfterDays: dueAfterDays ? Number(dueAfterDays) : null, maxSubmissions, passPercent, allowResubmission: true }); setCreatedId(result.id) }
          }, createdId ? tr("Assignment updated.") : tr("Assignment created."))
        }}>
          <Input label={tr("Title")} required maxLength={200} value={title} onChange={(event) => setTitle(event.target.value)} />
          <label>{tr("Instructions")}<textarea required maxLength={100000} value={instructions} onChange={(event) => setInstructions(event.target.value)} /></label>
          <label>{tr("Attach to lesson (optional)")}<select value={lessonId} onChange={(event) => setLessonId(event.target.value)}><option value="">{tr("Course-level assignment")}</option>{lessons.map((lesson) => <option key={lesson.id} value={lesson.id}>{lesson.label}</option>)}</select></label>
          <div className="sporg-fields">
            <Input label={tr("Due after enrollment (days; optional)")} type="number" min={1} value={dueAfterDays} onChange={(event) => setDueAfterDays(event.target.value)} />
            <Input label={tr("Maximum submissions")} type="number" min={1} max={100} value={maxSubmissions} onChange={(event) => setMaxSubmissions(Number(event.target.value))} />
            <Input label={tr("Pass score (%)")} type="number" min={0} max={100} value={passPercent} onChange={(event) => setPassPercent(Number(event.target.value))} />
          </div>
          <ActionNotice {...action} />
          <Button type="submit" disabled={action.busy}>{createdId ? tr("Save assignment") : tr("Create assignment")}</Button>{createdId && <Button type="button" variant="outline" onClick={() => { setCreatedId(""); setTitle(""); setInstructions(""); setLessonId(""); setDueAfterDays("") }}>{tr("Cancel edit")}</Button>}
        </form>
      )}
      {!editable && <p>{tr("This course version is read-only.")}</p>}
    </section>
  )
}
