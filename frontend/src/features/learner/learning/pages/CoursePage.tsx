import { useCallback, useMemo, useState } from "react"
import {
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Circle,
  ExternalLink,
  FileText,
  PlayCircle,
  RefreshCw,
} from "lucide-react"
import { useNavigate, useParams } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import { learningApi } from "../api/learningApi"
import { quizApi } from "@/features/shared/quiz/api/quizApi"
import MediaPanel from "@/features/shared/media/components/MediaPanel"
import LearningSessionControls from "@/features/learner/learning/components/LearningSessionControls"
import LearningPlayerLayout from "@/features/learner/learning/components/LearningPlayerLayout"
import LearnerAssignments from "@/features/shared/assignment/components/LearnerAssignments"
import LearnerAssignmentSubmission from "@/features/shared/assignment/components/LearnerAssignmentSubmission"
import type { Module, Resource } from "../types/learning.types"

export default function CoursePage() {
  useUiLocale()
  const { id = "" } = useParams()
  const navigate = useNavigate()
  const remote = useRemote(useCallback(() => learningApi.course(id), [id]))
  const assessmentHistory = useRemote(useCallback(() => quizApi.history(id), [id]))
  const lessonQuizHistory = useRemote(useCallback(() => quizApi.lessonQuizHistory(id), [id]))
  const availableAssessments = useRemote(useCallback(() => quizApi.available(id), [id]))
  const action = useAction(remote.reload)
  const [selectedLessonId, setSelectedLessonId] = useState<string | null>(null)
  const [assignmentHistoryRevision, setAssignmentHistoryRevision] = useState(0)

  const lessons = useMemo(
    () =>
      (remote.data?.modules ?? []).flatMap((module) =>
        module.lessons.map((lesson) => ({
          ...lesson,
          moduleId: module.id,
          moduleTitle: module.title,
          modulePosition: module.position,
        })),
      ),
    [remote.data],
  )
  const selected =
    lessons.find((lesson) => lesson.id === selectedLessonId) ??
    lessons.find((lesson) => !lesson.completed) ??
    lessons[0]
  const progress = remote.data
    ? remote.data.progress.completed
      ? 100
      : Math.min(
          99,
          remote.data.progress.totalLessons > 0
            ? Math.round(
                (remote.data.progress.completedLessons / remote.data.progress.totalLessons) *
                  100,
              )
            : lessons.length
              ? Math.round(
                  (lessons.filter((lesson) => lesson.completed).length / lessons.length) * 100,
                )
              : 0,
        )
    : 0
  const selectedIndex = selected ? lessons.findIndex((lesson) => lesson.id === selected.id) : -1
  const navigateLesson = (direction: -1 | 1) => {
    const next = lessons[selectedIndex + direction]
    if (next) setSelectedLessonId(next.id)
  }

  return (
    <>
      <RemoteState {...remote} retry={remote.reload} />
      {remote.data && (
        <LearningPlayerLayout
          courseTitle={remote.data.enrollment.title}
          version={remote.data.enrollment.version_no}
          progress={progress}
        >
          <div className="learning-player__grid">
            <section className="learning-player__content">
              <ActionNotice {...action} />
              {selected ? (
                <>
                  <header className="learning-player__content-header">
                    <div>
                      <p className="learning-player__eyebrow">
                        {tr("Module {module} · Lesson {lesson}", {
                          module: selected.modulePosition,
                          lesson: selected.position,
                        })}
                      </p>
                      <h1>{selected.title}</h1>
                      <p>{selected.moduleTitle}</p>
                    </div>
                    <span
                      className="learning-player__lesson-status"
                      data-completed={selected.completed}
                    >
                      {selected.completed ? (
                        <>
                          <CheckCircle2 size={15} /> {tr("Completed")}
                        </>
                      ) : (
                        <>
                          <PlayCircle size={15} /> {tr("In progress")}
                        </>
                      )}
                    </span>
                  </header>
                  <article className="learning-player__lesson-card">
                    <div className="learning-player__lesson-copy">
                      {selected.body || tr("This lesson has no text content.")}
                    </div>
                  </article>
                  <LearningSessionControls enrollmentId={id} lessonId={selected.id} />
                  {selected.resources.map((resource) => (
                    <ResourceCard key={resource.id} resource={resource} />
                  ))}
                  {selected.assignmentId && <LearnerAssignmentSubmission assignmentId={selected.assignmentId} enrollmentId={id} onSubmitted={() => { void remote.reload(); setAssignmentHistoryRevision((value) => value + 1) }} />}
                  <div className="learning-player__lesson-actions">
                    <Button
                      variant="outline"
                      disabled={selectedIndex <= 0}
                      onClick={() => navigateLesson(-1)}
                    >
                      <ChevronLeft size={16} /> {tr("Previous lesson")}
                    </Button>
                    <Button
                      disabled={
                        action.busy ||
                        selected.completed ||
                        selected.resources.some(
                          (resource) => resource.required && resource.completed === false,
                        )
                      }
                      onClick={() =>
                        void action.run(async () => {
                          await learningApi.completeLesson(id, selected.id)
                          await remote.reload()
                          const next = lessons[selectedIndex + 1]
                          if (next) setSelectedLessonId(next.id)
                        }, tr("Lesson completion recorded."))
                      }
                    >
                      {selected.completed ? (
                        <>
                          <Check size={16} /> {tr("Lesson completed")}
                        </>
                      ) : (
                        tr("Complete lesson")
                      )}
                    </Button>
                    <Button
                      variant="outline"
                      disabled={selectedIndex < 0 || selectedIndex >= lessons.length - 1}
                      onClick={() => navigateLesson(1)}
                    >
                      {tr("Next lesson")} <ChevronRight size={16} />
                    </Button>
                  </div>
                </>
              ) : (
                <div className="learning-player__empty">
                  <h1>{tr("Course content is being prepared")}</h1>
                  <p>{tr("There are no lessons available in this course version yet.")}</p>
                </div>
              )}

              <section className="learning-player__assessments">
                <div className="learning-player__section-heading">
                  <div>
                    <p className="learning-player__eyebrow">{tr("Knowledge check")}</p>
                    <h2>{tr("Assessments")}</h2>
                  </div>
                </div>
                <RemoteState {...availableAssessments} retry={availableAssessments.reload} />
                {availableAssessments.data?.map((assessment) => <article className="learning-player__assignment-card" key={assessment.id}>
                  <strong>{assessment.title}</strong><p>{assessment.kind === "QUIZ" ? tr("Quiz assessment") : tr("Written assignment assessment")} · {tr("Pass score")} {assessment.pass_percent}%</p>
                  <Button disabled={action.busy} onClick={() => void action.run(async () => {
                    const started = await quizApi.start(assessment.id, id)
                    navigate(`/app/attempts/${encodeURIComponent(started.attemptId)}`)
                  }, tr("Assessment started."))}>{tr("Start assessment")}</Button>
                </article>)}
                <div className="learning-player__assessment-row"><div><strong>{tr("Assessment history")}</strong><small>{tr("Saved final assessment attempts")}</small></div></div>
                <RemoteState {...assessmentHistory} retry={assessmentHistory.reload} />
                {assessmentHistory.data?.map((attempt, index) => <article className="learning-player__assignment-card" key={String(attempt.attempt_id ?? index)}><strong>{String(attempt.assessment_title ?? tr("Assessment"))}</strong><p>{String(attempt.status ?? "")} · {attempt.score_percent == null ? tr("No score") : `${Number(attempt.score_percent)}%`}</p><small>{attempt.started_at ? new Date(String(attempt.started_at)).toLocaleString() : ""}</small></article>)}
                <div className="learning-player__assessment-row"><div><strong>{tr("Lesson quiz history")}</strong><small>{tr("Submitted lesson quiz attempts")}</small></div></div>
                <RemoteState {...lessonQuizHistory} retry={lessonQuizHistory.reload} />
                {lessonQuizHistory.data?.map((attempt, index) => <article className="learning-player__assignment-card" key={String(attempt.attempt_id ?? index)}><strong>{String(attempt.quiz_title ?? tr("Lesson quiz"))}</strong><p>{String(attempt.status ?? "")} · {attempt.score_percent == null ? tr("No score") : `${Number(attempt.score_percent)}%`}</p><small>{attempt.started_at ? new Date(String(attempt.started_at)).toLocaleString() : ""}</small></article>)}
              </section>
              <LearnerAssignments key={assignmentHistoryRevision} enrollmentId={id} />
              <div className="learning-player__completion-note">
                <CheckCircle2 size={17} />
                <span>
                  {tr(
                    "Required lessons {completed} of {total}. Completion is evaluated by the server from lessons, required resources and required activities.",
                    {
                      completed: remote.data.progress.completedLessons,
                      total: remote.data.progress.totalLessons,
                    },
                  )}
                </span>
                <Button
                  variant="outline"
                  disabled={action.busy}
                  onClick={() =>
                    void action.run(
                      () => learningApi.evaluateCompletion(id),
                      tr("Completion status refreshed."),
                    )
                  }
                >
                  <RefreshCw size={15} /> {tr("Refresh")}
                </Button>
              </div>
            </section>

            <aside className="learning-player__curriculum" aria-label={tr("Course curriculum")}>
              <div className="learning-player__curriculum-heading">
                <p>{tr("Your course")}</p>
                <h2>{tr("Course content")}</h2>
                <small>
                  {tr("{modules} modules · {lessons} lessons", {
                    modules: remote.data.modules.length,
                    lessons: lessons.length,
                  })}
                </small>
                <div className="learning-player__curriculum-progress">
                  <span style={{ width: `${progress}%` }} />
                </div>
                <small>{tr("{progress}% complete", { progress })}</small>
              </div>
              <div className="learning-player__modules">
                {remote.data.modules.map((module) => (
                  <ModuleList
                    key={module.id}
                    module={module}
                    selectedId={selected?.id}
                    onSelect={setSelectedLessonId}
                  />
                ))}
                {!remote.data.modules.length && (
                  <p className="learning-player__assessment-empty">{tr("No modules available.")}</p>
                )}
              </div>
            </aside>
          </div>
        </LearningPlayerLayout>
      )}
    </>
  )
}

function ModuleList({
  module,
  selectedId,
  onSelect,
}: {
  module: Module
  selectedId?: string
  onSelect: (id: string) => void
}) {
  const done = module.lessons.filter((lesson) => lesson.completed).length
  return (
    <details
      className="learning-player__module"
      open={module.lessons.some((lesson) => lesson.id === selectedId)}
    >
      <summary>
        <strong>
          {module.position}. {module.title}
        </strong>
        <small>{tr("{done} of {total} lessons", { done, total: module.lessons.length })}</small>
        <ChevronDown size={15} />
      </summary>
      <div className="learning-player__lesson-list">
        {module.lessons.map((lesson) => (
          <button
            key={lesson.id}
            type="button"
            className={`learning-player__lesson-button${lesson.id === selectedId ? " is-selected" : ""}${lesson.completed ? " is-complete" : ""}`}
            onClick={() => onSelect(lesson.id)}
          >
            <span>{lesson.completed ? <Check size={13} /> : <Circle size={12} />}</span>
            <span>
              <strong>
                {lesson.position}. {lesson.title}
              </strong>
              <small>{tr("{count} learning resources", { count: lesson.resources.length })}</small>
            </span>
          </button>
        ))}
      </div>
    </details>
  )
}

function ResourceCard({
  resource,
}: {
  resource: Resource
}) {
  const Icon = resource.kind === "VIDEO" ? PlayCircle : FileText
  return (
    <article className="learning-player__resource">
      <header>
        <div className="learning-player__resource-title">
          <span className="learning-player__resource-icon">
            <Icon size={17} />
          </span>
          <div>
            <h3>{resource.title}</h3>
            <small className="learning-player__resource-meta">
              {resource.kind} · {resource.required ? tr("Required") : tr("Optional")}
            </small>
          </div>
        </div>
        {resource.completed !== undefined && <span className="learning-player__resource-meta">
          {resource.completed ? (
            <>
              <CheckCircle2 size={14} /> {tr("Completed")}
            </>
          ) : (
            tr("Not completed")
          )}
        </span>}
      </header>
      {resource.body && <p>{resource.body}</p>}
      {resource.url && /^https?:\/\//i.test(resource.url) && (
        <a
          className="learning-player__resource-link"
          href={resource.url}
          target="_blank"
          rel="noreferrer"
        >
          <ExternalLink size={14} /> {tr("Open resource")}
        </a>
      )}
      {["FILE", "VIDEO", "AUDIO", "IMAGE"].includes(resource.kind) && (
        resource.libraryResourceId ? <MediaPanel scope="RESOURCE" target={resource.libraryResourceId} /> : <small>{tr("Attached files are unavailable because the course outline has no library resource ID.")}</small>
      )}
    </article>
  )
}
