import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useEffect, useRef, useState } from "react"
import type { CourseOutline, CourseRecord, CourseResource } from "../types/course.types"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import { libraryApi } from "@/features/shared/library/api/libraryApi"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"

function FilePreview({ resource }: { resource: CourseResource }) {
  useUiLocale()
  const libraryResourceId = resource.libraryResourceId ?? ""
  const remote = useRemote(
    useCallback(() => libraryResourceId ? libraryApi.media(libraryResourceId) : Promise.resolve([]), [libraryResourceId]),
  )
  const [urls, setUrls] = useState<Record<string, string>>({})
  const [error, setError] = useState("")
  const retained = useRef<string[]>([])
  useEffect(() => () => retained.current.forEach((url) => URL.revokeObjectURL(url)), [])

  return (
    <>
      {!libraryResourceId ? (
        <p role="status">{tr("This course link has no library resource ID; file preview is unavailable.")}</p>
      ) : (
        <RemoteState {...remote} retry={remote.reload} />
      )}
      {error && <p role="alert">{error}</p>}
      {remote.data?.length === 0 && <p>{tr("No files are attached to this library resource.")}</p>}
      {remote.data?.map((file) => (
        <div className="sporg-preview-file" key={file.id}>
          <strong>{file.name}</strong>
          <div className="sporg-actions">
            <Button variant="outline" onClick={() => void mediaApi.playback(file.id).then((link) => {
              setUrls((old) => ({ ...old, [file.id]: link.url }))
            }).catch((reason: unknown) => setError(reason instanceof Error ? reason.message : tr("Unable to load preview.")))}>
              {tr("Load preview")}
            </Button>
            <Button variant="outline" onClick={() => void mediaApi.save(file).catch((reason: unknown) => setError(reason instanceof Error ? reason.message : tr("Unable to download file.")))}>
              {tr("Download")}
            </Button>
          </div>
          {urls[file.id] && (file.mimeType.startsWith("image/") ? <img src={urls[file.id]} alt={file.name} /> : file.mimeType.startsWith("video/") ? <video src={urls[file.id]} controls /> : file.mimeType.startsWith("audio/") ? <audio src={urls[file.id]} controls /> : file.mimeType === "application/pdf" ? <iframe src={urls[file.id]} title={file.name} /> : <p>{tr("Use download to open this file.")}</p>)}
        </div>
      ))}
    </>
  )
}

export function CoursePreview({ course, outline }: { course: CourseRecord; outline: CourseOutline }) {
  useUiLocale()
  const lessons = outline.modules.flatMap((module) => module.lessons)
  const [selected, setSelected] = useState(lessons[0]?.id ?? "")
  const lesson = lessons.find((item) => item.id === selected) ?? lessons[0]
  const resources = lesson?.resources ?? []

  return (
    <>
      <section className="sporg-card">
        <span className="sporg-badge">{tr("AUTHOR PREVIEW · v")}{outline.version.version_no} · {outline.version.status}</span>
        <h2>{outline.version.title ?? course.title}</h2>
        <p>{outline.version.summary ?? course.summary}</p>
        <p>{tr("This preview does not enroll you, record progress, submit attempts or count marketing views. Course completion and certification are separate.")}</p>
      </section>
      <div className="sporg-studio-layout">
        <aside className="sporg-outline-nav" aria-label={tr("Course contents")}>
          {outline.modules.map((module) => (
            <section key={module.id}>
              <strong>{module.title}</strong>
              {module.lessons.map((item) => (
                <button key={item.id} aria-current={lesson?.id === item.id ? "true" : undefined} onClick={() => setSelected(item.id)}>
                  {item.position}. {item.title}
                </button>
              ))}
            </section>
          ))}
        </aside>
        <section className="sporg-card sporg-preview-content">
          <h2>{lesson?.title ?? tr("No lessons yet")}</h2>
          <p className="sporg-lesson-body">{lesson?.body}</p>
          {resources.map((resource) => (
            <article key={resource.id}>
              <h3>{resource.title}</h3>
              <small>{resource.kind} · {resource.required ? tr("Required") : tr("Optional")}</small>
              {resource.body && <p className="sporg-lesson-body">{resource.body}</p>}
              {resource.url && /^https:\/\//i.test(resource.url) && <a href={resource.url} target="_blank" rel="noreferrer">{tr("Open learning link ↗")}</a>}
              {!resource.body && !resource.url && <FilePreview resource={resource} />}
            </article>
          ))}
          <h3>{tr("Lesson activities")}</h3>
          {lesson?.lessonQuizId ? <p>{tr("Quiz attached")} · {lesson.lessonQuizId}</p> : <p>{tr("No lesson quiz linked in this outline.")}</p>}
          {lesson?.assignmentId ? <p>{tr("Assignment attached")} · {lesson.assignmentId}</p> : <p>{tr("No lesson assignment linked in this outline.")}</p>}
          <p role="note">{tr("The backend outline exposes activity IDs, but has no read endpoints for quiz questions, assessment configuration or assignment rubric. Their details cannot be previewed here yet.")}</p>
          <h3>{tr("Final assessment")}</h3>
          <p role="note">{tr("The backend currently has assessment create/attach/attempt commands but no course-version assessment read endpoint. Final assessment details are omitted from this preview.")}</p>
        </section>
      </div>
    </>
  )
}
