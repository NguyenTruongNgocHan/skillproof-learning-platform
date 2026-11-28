import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useState } from "react"
import { courseApi } from "../api/courseApi"
import type { CourseOutline, CourseVersion } from "../types/course.types"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"

function outlineSummary(outline: CourseOutline) {
  return {
    title: outline.version.title,
    summary: outline.version.summary,
    modules: outline.modules.map((module) => ({
      position: module.position,
      title: module.title,
      lessons: module.lessons.map((lesson) => ({
        position: lesson.position,
        title: lesson.title,
        body: lesson.body,
        quizId: lesson.lessonQuizId ?? null,
        assignmentId: lesson.assignmentId ?? null,
        resources: (lesson.resources ?? []).map((resource) => ({
          position: resource.position,
          title: resource.title,
          kind: resource.kind,
          libraryResourceId: resource.libraryResourceId ?? null,
          required: resource.required,
        })),
      })),
    })),
  }
}

export function CourseVersionComparison({ versions, current }: { versions: CourseVersion[]; current: string }) {
  useUiLocale()
  const [baseline, setBaseline] = useState("")
  const remote = useRemote(useCallback(async () => {
    if (!baseline) return null
    const [before, after] = await Promise.all([courseApi.outline(baseline), courseApi.outline(current)])
    return { before: outlineSummary(before), after: outlineSummary(after) }
  }, [baseline, current]))
  const keys = remote.data ? Object.keys(remote.data.before) as (keyof typeof remote.data.before)[] : []

  return (
    <section className="sporg-card">
      <h2>{tr("Compare course versions")}</h2>
      <p>{tr("This comparison uses the course outline endpoint and compares version title, summary, module/lesson structure, linked quiz and assignment IDs, and linked library resources.")}</p>
      <p role="note">{tr("Assessment configuration, question links/options, assignment instructions/rubrics, resource files, and offer history are not returned by the backend outline API, so they are not included.")}</p>
      <label>
        {tr("Compare current version against")}
        <select value={baseline} onChange={(event) => setBaseline(event.target.value)}>
          <option value="">{tr("Choose another version")}</option>
          {versions.filter((version) => version.id !== current).map((version) => (
            <option key={version.id} value={version.id}>{tr("v")}{version.version_no} · {version.status}</option>
          ))}
        </select>
      </label>
      {baseline && <RemoteState {...remote} retry={remote.reload} />}
      {remote.data && keys.map((key) => {
        const before = remote.data!.before[key]
        const after = remote.data!.after[key]
        return (
          <details key={key}>
            <summary>{JSON.stringify(before) === JSON.stringify(after) ? tr("Unchanged") : tr("Changed")} · {key}</summary>
            <div className="sporg-grid">
              <section><h3>{tr("Baseline")}</h3><pre className="sporg-diff-json">{JSON.stringify(before, null, 2)}</pre></section>
              <section><h3>{tr("Current")}</h3><pre className="sporg-diff-json">{JSON.stringify(after, null, 2)}</pre></section>
            </div>
          </details>
        )
      })}
    </section>
  )
}
