import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { ArrowRight, BookOpen, CheckCircle2, Clock3, Compass } from "lucide-react"
import { useEffect, useMemo, useState, type CSSProperties } from "react"
import { Link } from "react-router-dom"

import { learningApi } from "@/features/learner/learning/api/learningApi"
import type { Enrollment, Progress } from "@/features/learner/learning/types/learning.types"
import LearnerShell from "@/layouts/LearnerShell"
import Button from "@/components/ui/Button"
import "../styles/my-space-overview.css"

export default function MyLearningPage() {
  useUiLocale()

  const [items, setItems] = useState<Enrollment[]>([])
  const [progressByEnrollment, setProgressByEnrollment] = useState<Record<string, Progress>>({})
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(true)

  async function load() {
    setLoading(true)
    try {
      const enrollments = await learningApi.mine()
      setItems(enrollments)
      // Keep the overview bounded while showing actual version-scoped progress.
      const progressRows = await Promise.all(
        enrollments.slice(0, 8).map(async (enrollment) => {
          try {
            return [enrollment.id, (await learningApi.course(enrollment.id)).progress] as const
          } catch {
            return [enrollment.id, null] as const
          }
        }),
      )
      setProgressByEnrollment(
        Object.fromEntries(
          progressRows.filter((row): row is readonly [string, Progress] => row[1] !== null),
        ),
      )
      setError("")
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "We couldn't load your learning right now.")
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    void load()
  }, [])

  const active = useMemo(() => items.filter((item) => item.status === "ACTIVE"), [items])
  const completed = useMemo(() => items.filter((item) => item.status === "COMPLETED"), [items])
  const courseCompletionRate = items.length
    ? Math.round((completed.length / items.length) * 100)
    : 0

  return (
    <LearnerShell>
      <section className="learner-page learner-page--learning">
        <header className="learner-page__hero">
          <div>
            <p className="learner-page__intro">{tr("Your learning")}</p>
            <h1>{tr("Keep moving forward.")}</h1>
            <p>
              {tr(
                "Return to what you are learning now, or revisit something you have already completed.",
              )}
            </p>
          </div>
          <Link to="/catalog" className="learner-page__hero-action">
            <Compass size={18} /> {tr("Explore courses")}
          </Link>
        </header>

        {!loading && !error && (
          <section className="my-learning-overview" aria-label={tr("Learning overview")}>
            <article>
              <span>{tr("Enrolled courses")}</span>
              <strong>{items.length}</strong>
              <small>{tr("Each enrollment stays linked to its course version.")}</small>
            </article>
            <article>
              <span>{tr("In progress")}</span>
              <strong>{active.length}</strong>
              <small>{tr("Continue learning from your course workspace.")}</small>
            </article>
            <article>
              <span>{tr("Completed")}</span>
              <strong>{completed.length}</strong>
              <small>{tr("Completion is evaluated from course requirements.")}</small>
            </article>
          </section>
        )}

        {!loading && !error && items.length > 0 && (
          <section className="my-learning-mix" aria-label={tr("Enrollment completion chart")}>
            <div
              className="my-learning-mix__chart"
              style={{ "--completed-share": `${courseCompletionRate}%` } as CSSProperties}
              role="img"
              aria-label={tr("{completed} of {total} enrolled courses completed", {
                completed: completed.length,
                total: items.length,
              })}
            >
              <div>
                <strong>{courseCompletionRate}%</strong>
                <small>{tr("Completed")}</small>
              </div>
            </div>
            <div className="my-learning-mix__legend">
              <p className="my-learning-mix__eyebrow">{tr("COURSE LIFECYCLE")}</p>
              <h2>{tr("Your enrollment mix")}</h2>
              <p>
                {tr(
                  "A snapshot of courses you enrolled in, based on server recorded completion status.",
                )}
              </p>
              <div>
                <span className="my-learning-mix__dot is-active" />
                <strong>{active.length}</strong>
                <span>{tr("In progress")}</span>
              </div>
              <div>
                <span className="my-learning-mix__dot is-complete" />
                <strong>{completed.length}</strong>
                <span>{tr("Completed")}</span>
              </div>
            </div>
            <aside className="my-learning-mix__note">
              <CheckCircle2 size={18} />
              <span>
                {tr("Completion follows the requirements for each enrolled course version.")}
              </span>
            </aside>
          </section>
        )}

        {!loading && !error && active.length > 0 && (
          <section className="my-learning-progress" aria-label={tr("Course progress dashboard")}>
            <header>
              <div>
                <span>{tr("PROGRESS SNAPSHOT")}</span>
                <h2>{tr("Your learning progress")}</h2>
                <p>
                  {tr(
                    "Progress is calculated from required lesson completion in each enrolled course version.",
                  )}
                </p>
              </div>
              <Link to="/app/activity">
                {tr("Learning activity")} <ArrowRight size={15} />
              </Link>
            </header>
            <div className="my-learning-progress__rows">
              {active.slice(0, 8).map((item) => {
                const progress = progressByEnrollment[item.id]
                const percent =
                  item.status === "COMPLETED"
                    ? 100
                    : progress && progress.totalLessons > 0
                      ? Math.min(
                          99,
                          Math.round((progress.completedLessons / progress.totalLessons) * 100),
                        )
                      : 0
                return (
                  <article className="my-learning-progress__row" key={item.id}>
                    <div className="my-learning-progress__title">
                      <strong>{item.title}</strong>
                      <small>{tr("Course version {version}", { version: item.version_no })}</small>
                    </div>
                    <div
                      className="my-learning-progress__track"
                      role="progressbar"
                      aria-label={`${item.title} ${tr("progress")}`}
                      aria-valuemin={0}
                      aria-valuemax={100}
                      aria-valuenow={percent}
                    >
                      <span style={{ width: `${percent}%` }} />
                    </div>
                    <b>{percent}%</b>
                    <small className="my-learning-progress__detail">
                      {progress
                        ? tr("{done} of {total} learning items", {
                            done: progress.completedLessons,
                            total: progress.totalLessons,
                          })
                        : tr("Progress details unavailable")}
                    </small>
                  </article>
                )
              })}
            </div>
          </section>
        )}

        {loading ? (
          <div className="learner-state" role="status">
            <span className="learner-state__pulse" />
            {tr("Loading your learning…")}
          </div>
        ) : error ? (
          <div className="learner-state learner-state--error" role="alert">
            <strong>{tr("We couldn't open your learning.")}</strong>
            <span>{error}</span>
            <Button variant="outline" onClick={() => void load()}>
              {tr("Try again")}
            </Button>
          </div>
        ) : items.length === 0 ? (
          <section className="learner-empty learner-empty--wide">
            <span className="learner-empty__icon">
              <BookOpen size={24} />
            </span>
            <h2>{tr("Your first course is waiting.")}</h2>
            <p>{tr("Explore published courses and choose one that fits your goals.")}</p>
            <Button asChild>
              <Link to="/catalog">
                {tr("Explore courses")}
                <ArrowRight size={16} />
              </Link>
            </Button>
          </section>
        ) : (
          <>
            <section className="learner-content-section">
              <div className="learner-content-section__heading">
                <div>
                  <h2>{tr("In progress")}</h2>
                  <p>
                    {active.length
                      ? tr("Pick up where you left off.")
                      : tr("Nothing active right now.")}
                  </p>
                </div>
                <span>{active.length}</span>
              </div>
              {active.length ? (
                <div className="learning-list">
                  {active.map((item, index) => (
                    <Link className="learning-row" to={`/app/learning/${item.id}`} key={item.id}>
                      <span className="learning-row__index">
                        {String(index + 1).padStart(2, "0")}
                      </span>
                      <span className="learning-row__body">
                        <strong>{item.title}</strong>
                        <small>{item.summary || tr("Continue your learning journey.")}</small>
                      </span>
                      <span className="learning-row__meta">
                        <Clock3 size={14} /> {tr("Version")}
                        {item.version_no}
                      </span>
                      <ArrowRight className="learning-row__arrow" size={18} />
                    </Link>
                  ))}
                </div>
              ) : null}
            </section>

            {completed.length ? (
              <section className="learner-content-section learner-content-section--quiet">
                <div className="learner-content-section__heading">
                  <div>
                    <h2>{tr("Completed")}</h2>
                    <p>{tr("Learning you can return to whenever you need it.")}</p>
                  </div>
                  <span>{completed.length}</span>
                </div>
                <div className="learning-completed-grid">
                  {completed.map((item) => (
                    <Link
                      className="learning-completed"
                      to={`/app/learning/${item.id}`}
                      key={item.id}
                    >
                      <CheckCircle2 size={20} />
                      <span>
                        <strong>{item.title}</strong>
                        <small>
                          {tr("Review learning · Version")}
                          {item.version_no}
                        </small>
                      </span>
                      <ArrowRight size={16} />
                    </Link>
                  ))}
                </div>
              </section>
            ) : null}
          </>
        )}
      </section>
    </LearnerShell>
  )
}
