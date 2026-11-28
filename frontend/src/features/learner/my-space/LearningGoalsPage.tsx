import { useCallback, useState, type FormEvent } from "react"
import { ArrowUpRight, CalendarDays, Check, Clock3, Pencil, Plus, Target, Trash2 } from "lucide-react"
import { Link } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { courseApi } from "@/features/shared/course/api/courseApi"
import LearnerShell from "@/layouts/LearnerShell"
import Button from "@/components/ui/Button"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { useAction, useRemote } from "@/hooks/useRemote"
import { learningGoalsApi, type LearningGoal, type LearningGoalInput } from "./learningGoalsApi"
import "./learning-goals.css"

type Skill = { id: string; code: string; name: string; domain_name: string }
const emptyInput: LearningGoalInput = {
  title: "", skillId: null, currentProficiency: null, targetProficiency: null,
  targetDate: null, weeklyGoalMinutes: null, isPrimary: false, status: "ACTIVE",
}
const nullableNumber = (value: string) => value.trim() === "" ? null : Number(value)

export default function LearningGoalsPage() {
  useUiLocale()
  const goals = useRemote(useCallback(() => learningGoalsApi.list(), []))
  const skills = useRemote(useCallback(() => courseApi.activeSkills(), []))
  const [form, setForm] = useState<LearningGoalInput>(emptyInput)
  const [editing, setEditing] = useState<string | null>(null)
  const action = useAction(goals.reload)

  function beginEdit(goal: LearningGoal) {
    setEditing(goal.id)
    setForm({
      title: goal.title, skillId: goal.skill_id, currentProficiency: goal.current_proficiency,
      targetProficiency: goal.target_proficiency, targetDate: goal.target_date,
      weeklyGoalMinutes: goal.weekly_goal_minutes, isPrimary: goal.is_primary, status: goal.status,
    })
  }
  function resetForm() { setEditing(null); setForm(emptyInput) }
  async function save(event: FormEvent) {
    event.preventDefault()
    if (!form.title.trim()) return
    await action.run(async () => {
      const normalized = { ...form, title: form.title.trim() }
      if (editing) await learningGoalsApi.update(editing, normalized)
      else await learningGoalsApi.create(normalized)
      resetForm()
    }, editing ? tr("Learning goal updated.") : tr("Learning goal saved."))
  }
  async function archive(goal: LearningGoal) {
    if (!window.confirm(tr("Archive “{title}”? It will stop affecting personalized course recommendations.", { title: goal.title }))) return
    await action.run(() => learningGoalsApi.archive(goal.id), tr("Learning goal archived."))
    if (editing === goal.id) resetForm()
  }
  const rows = goals.data ?? []
  const active = rows.filter((goal) => goal.status === "ACTIVE")
  const primary = active.find((goal) => goal.is_primary)

  return <LearnerShell>
    <main className="learning-goals sporg">
      <header className="learning-goals__hero">
        <div><span className="learning-goals__eyebrow"><Target size={15}/>{tr("PERSONAL LEARNING PLAN")}</span><h1>{tr("Learning goals")}</h1><p>{tr("Choose the skills and outcomes you are working toward. Your active goals help rank course recommendations and shape your assistant suggestions.")}</p></div>
        <Link to="/catalog" className="learning-goals__explore">{tr("Explore courses")}<ArrowUpRight size={16}/></Link>
      </header>

      <ActionNotice {...action} />
      <div className="learning-goals__summary">
        <article><span>{tr("Active goals")}</span><strong>{active.length}</strong><small>{tr("Personal targets in progress")}</small></article>
        <article><span>{tr("Primary focus")}</span><strong className="learning-goals__summary-focus">{primary?.skill_name ?? primary?.title ?? tr("Not set")}</strong><small>{tr("Used first in your recommendations")}</small></article>
        <article><span>{tr("Weekly commitment")}</span><strong>{active.reduce((sum, goal) => sum + (goal.weekly_goal_minutes ?? 0), 0)} <small>{tr("min")}</small></strong><small>{tr("Combined across active goals")}</small></article>
      </div>

      <div className="learning-goals__layout">
        <section className="learning-goals__list-panel">
          <div className="learning-goals__section-head"><div><h2>{tr("Your goals")}</h2><p>{tr("Set a measurable target and adjust it as you progress.")}</p></div><span>{rows.length} {tr("goals")}</span></div>
          <RemoteState {...goals} retry={goals.reload}/>
          {!goals.loading && rows.length === 0 && <div className="learning-goals__empty"><Target size={25}/><strong>{tr("Start with one outcome")}</strong><p>{tr("For example, build a foundation in Python or prepare for a cloud certification.")}</p><Button onClick={resetForm}><Plus size={15}/>{tr("Create a goal")}</Button></div>}
          <div className="learning-goals__cards">{rows.map((goal) => <article key={goal.id} className={`learning-goal-card${goal.is_primary ? " is-primary" : ""}`}>
            <div className="learning-goal-card__top"><span className="learning-goal-card__status" data-status={goal.status}>{tr(goal.status)}</span>{goal.is_primary && <span className="learning-goal-card__primary"><Check size={12}/>{tr("Primary focus")}</span>}</div>
            <h3>{goal.title}</h3><p>{goal.skill_name ? `${goal.skill_name}${goal.skill_code ? ` · ${goal.skill_code}` : ""}` : tr("General goal")}</p>
            {(goal.current_proficiency != null || goal.target_proficiency != null) && <div className="learning-goal-card__progress"><div><span>{tr("Current")}</span><strong>{goal.current_proficiency ?? 0}%</strong></div><div><span>{tr("Target")}</span><strong>{goal.target_proficiency ?? "—"}{goal.target_proficiency != null ? "%" : ""}</strong></div><div className="learning-goal-card__track"><span style={{ width: `${Math.min(100, goal.target_proficiency ? (goal.current_proficiency ?? 0) / goal.target_proficiency * 100 : 0)}%` }}/></div></div>}
            <div className="learning-goal-card__meta">{goal.target_date && <span><CalendarDays size={14}/>{new Date(`${goal.target_date}T00:00:00`).toLocaleDateString()}</span>}{goal.weekly_goal_minutes != null && <span><Clock3 size={14}/>{goal.weekly_goal_minutes} {tr("min/week")}</span>}</div>
            <div className="learning-goal-card__actions"><Button variant="outline" onClick={() => beginEdit(goal)}><Pencil size={14}/>{tr("Edit")}</Button><Button variant="outline" onClick={() => void archive(goal)} disabled={action.busy}><Trash2 size={14}/>{tr("Archive")}</Button></div>
          </article>)}</div>
        </section>

        <aside className="learning-goals__form-panel">
          <div className="learning-goals__section-head"><div><h2>{tr(editing ? "Edit goal" : "Create a goal")}</h2><p>{tr("Only you can see your personal targets.")}</p></div>{editing && <button type="button" className="learning-goals__text-button" onClick={resetForm}>{tr("Cancel edit")}</button>}</div>
          <RemoteState {...skills} retry={skills.reload}/>
          <form onSubmit={(event) => void save(event)} className="learning-goals__form">
            <label>{tr("Goal title")}<input required maxLength={160} value={form.title} onChange={(event) => setForm({ ...form, title: event.target.value })} placeholder={tr("e.g. Become job-ready in data analysis")}/></label>
            <label>{tr("Skill focus")}<select value={form.skillId ?? ""} onChange={(event) => setForm({ ...form, skillId: event.target.value || null })}><option value="">{tr("General goal")}</option>{(skills.data ?? []).map((skill: Skill) => <option key={skill.id} value={skill.id}>{skill.domain_name ? `${skill.domain_name} · ` : ""}{skill.name}</option>)}</select></label>
            <div className="learning-goals__form-row"><label>{tr("Current level (%)")}<input type="number" min="0" max="100" step="0.01" value={form.currentProficiency ?? ""} onChange={(event) => setForm({ ...form, currentProficiency: nullableNumber(event.target.value) })}/></label><label>{tr("Target level (%)")}<input type="number" min={form.currentProficiency ?? 0} max="100" step="0.01" value={form.targetProficiency ?? ""} onChange={(event) => setForm({ ...form, targetProficiency: nullableNumber(event.target.value) })}/></label></div>
            <div className="learning-goals__form-row"><label>{tr("Target date")}<input type="date" value={form.targetDate ?? ""} onChange={(event) => setForm({ ...form, targetDate: event.target.value || null })}/></label><label>{tr("Weekly minutes")}<input type="number" min="0" max="10080" step="15" value={form.weeklyGoalMinutes ?? ""} onChange={(event) => setForm({ ...form, weeklyGoalMinutes: nullableNumber(event.target.value) })}/></label></div>
            {editing && <label>{tr("Status")}<select value={form.status} onChange={(event) => setForm({ ...form, status: event.target.value as LearningGoalInput["status"], isPrimary: event.target.value === "ACTIVE" && form.isPrimary })}><option value="ACTIVE">{tr("ACTIVE")}</option><option value="PAUSED">{tr("PAUSED")}</option><option value="COMPLETED">{tr("COMPLETED")}</option></select></label>}
            <label className="learning-goals__primary-check"><input type="checkbox" checked={form.isPrimary} disabled={form.status !== "ACTIVE"} onChange={(event) => setForm({ ...form, isPrimary: event.target.checked })}/><span>{tr("Make this my primary focus")}</span></label>
            <Button type="submit" disabled={action.busy || !form.title.trim()}><Check size={15}/>{tr(editing ? "Save goal" : "Add goal")}</Button>
          </form>
        </aside>
      </div>
    </main>
  </LearnerShell>
}
