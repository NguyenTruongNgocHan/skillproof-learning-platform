import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import type { CourseOutline } from "@/features/shared/course/types/course.types"
export default function CourseReviewOutline({ outline }: { outline: CourseOutline }) {
  useUiLocale()
  return <div className="platform-stack">
    <h3>{tr("Version")} {outline.version.version_no} · {outline.version.status}</h3>
    <p>{tr("Course outline loaded from the published backend outline endpoint. Assessment and assignment detail APIs are not currently exposed to this review screen.")}</p>
    {outline.modules.map((module) => <section key={module.id}>
      <h3>{module.position}. {module.title}</h3>
      {module.lessons.map((lesson) => <article key={lesson.id} className="sporg-card">
        <h4>{lesson.position}. {lesson.title}</h4><p className="sporg-lesson-body">{lesson.body}</p>
        {lesson.resources?.map((resource) => <div key={resource.id} className="sporg-row"><div><strong>{resource.title}</strong><small>{resource.kind} · {resource.required ? tr("Required") : tr("Optional")}</small></div></div>)}
      </article>)}
    </section>)}
  </div>
}
