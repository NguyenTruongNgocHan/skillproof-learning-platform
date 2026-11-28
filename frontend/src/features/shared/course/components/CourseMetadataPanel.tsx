import { useEffect, useState } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { courseApi } from "../api/courseApi"
import "../styles/course-skills-editor.css"

type Skill = { id: string; code: string; name: string; domain_name: string }

export interface CourseMetadata { domainTag: string; difficulty: "UNSPECIFIED" | "BEGINNER" | "INTERMEDIATE" | "ADVANCED"; skills: string[]; prerequisiteText: string }

export function CourseMetadataPanel({ versionId, editable, onChanged }: { versionId: string; editable: boolean; onChanged: () => void }) {
  useUiLocale()
  const [catalog, setCatalog] = useState<Skill[]>([])
  const [selected, setSelected] = useState<Record<string, number>>({})
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState("")
  const [saved, setSaved] = useState(false)

  useEffect(() => {
    let active = true
    setLoading(true)
    Promise.all([courseApi.activeSkills(), courseApi.versionSkills(versionId)])
      .then(([available, current]) => {
        if (!active) return
        setCatalog(available)
        setSelected(Object.fromEntries(current.skills.map((item) => [item.skill_id, Number(item.weight)])))
        setError("")
      })
      .catch((cause: unknown) => {
        if (active) setError(cause instanceof Error ? cause.message : tr("Could not load course skills."))
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [versionId])

  async function save() {
    setSaving(true)
    setError("")
    setSaved(false)
    try {
      await courseApi.replaceVersionSkills(versionId, Object.entries(selected).map(([skillId, weight]) => ({ skillId, weight })))
      setSaved(true)
      onChanged()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Could not save course skills."))
    } finally {
      setSaving(false)
    }
  }

  return <section className="sporg-card course-skills-editor">
    <header className="course-skills-editor__header">
      <div><h2>{tr("Course skills")}</h2><p>{tr("Skills are used to match this course with learner goals and recommendation keywords.")}</p></div>
      {editable && <button type="button" className="course-skills-editor__save" disabled={loading || saving} onClick={save}>{saving ? tr("Saving…") : tr("Save skills")}</button>}
    </header>
    {loading ? <p>{tr("Loading skills…")}</p> : catalog.length === 0 ? <p>{tr("No active skills are configured yet.")}</p> :
      <div className="course-skills-editor__list">{catalog.map((skill) => <label key={skill.id}>
        <input type="checkbox" checked={selected[skill.id] != null} disabled={!editable || saving} onChange={(event) => setSelected((current) => {
          const next = { ...current }
          if (event.target.checked) next[skill.id] = 1
          else delete next[skill.id]
          return next
        })} />
        <span><strong>{skill.name}</strong><small>{skill.domain_name} · {skill.code}</small></span>
        {selected[skill.id] != null && <input aria-label={tr("Skill weight for {skill}", { skill: skill.name })} type="number" min="0.01" max="100" step="0.01" value={selected[skill.id]} disabled={!editable || saving} onChange={(event) => setSelected((current) => ({ ...current, [skill.id]: Number(event.target.value) }))} />}
      </label>)}</div>}
    {error && <p className="course-skills-editor__error" role="alert">{error}</p>}
    {saved && <p className="course-skills-editor__success" role="status">{tr("Course skills saved.")}</p>}
    {!editable && <small>{tr("Published course metadata is read only; create a new draft version to edit it.")}</small>}
  </section>
}
