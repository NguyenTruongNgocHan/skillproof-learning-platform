import { useCallback } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { courseApi } from "@/features/shared/course/api/courseApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"

export function PublicCoursePreview({ courseId: _courseId, versionId }: { courseId: string; versionId: string }) {
  useUiLocale()
  const remote = useRemote(useCallback(() => courseApi.outline(versionId), [versionId]))
  return <section className="sporg-card"><h2>{tr("Course outline")}</h2><p>{tr("The backend exposes the published outline. It does not store a separate per-lesson public-preview flag or file-preview endpoint.")}</p><RemoteState {...remote} retry={remote.reload}/>{remote.data?.modules.map((module) => <section key={module.id}><h3>{module.position}. {module.title}</h3>{module.lessons.map((lesson) => <article key={lesson.id}><h4>{lesson.position}. {lesson.title}</h4>{lesson.resources?.map((resource) => <p key={resource.id}>{resource.title} · {resource.kind}</p>)}</article>)}</section>)}</section>
}
