import { date, t as tr, useLocale as useUiLocale } from "@/locales/index"
import {
  ArrowRight,
  BadgeCheck,
  BookOpen,
  CheckCircle2,
  CircleDashed,
  ShieldCheck,
} from "lucide-react"
import { useEffect, useState } from "react"
import { Link } from "react-router-dom"

import { eligibilityApi } from "@/features/learner/eligibility/api/eligibilityApi"
import type { CompletionEvidence } from "@/features/learner/eligibility/types/eligibility.types"
import { learningApi } from "@/features/learner/learning/api/learningApi"
import type { Enrollment } from "@/features/learner/learning/types/learning.types"
import LearnerShell from "@/layouts/LearnerShell"
import Button from "@/components/ui/Button"

export default function EligibilityPage() {
  useUiLocale()

  const [enrollments, setEnrollments] = useState<Enrollment[]>([])
  const [evidence, setEvidence] = useState<Record<string, CompletionEvidence>>({})
  const [busyId, setBusyId] = useState<string | null>(null)
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    learningApi
      .mine()
      .then(setEnrollments)
      .catch((cause) =>
        setError(
          cause instanceof Error ? cause.message : "We couldn't load your learning evidence.",
        ),
      )
      .finally(() => setLoading(false))
  }, [])

  async function evaluate(enrollmentId: string) {
    setBusyId(enrollmentId)
    setError("")
    try {
      const result = await eligibilityApi.evaluateCompletion(enrollmentId)
      setEvidence((current) => ({ ...current, [enrollmentId]: result }))
      setEnrollments(await learningApi.mine())
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "We couldn't refresh completion evidence right now.",
      )
    } finally {
      setBusyId(null)
    }
  }

  return (
    <LearnerShell>
      <section className="learner-page learner-page--achievements">
        <header className="achievement-hero">
          <div>
            <span>
              <ShieldCheck size={16} /> {tr("Evidence, not decoration")}
            </span>
            <h1>
              {tr("See what your progress")}
              <br />
              {tr("can")}
              <em>{tr("prove.")}</em>
            </h1>
            <p>
              {tr(
                "SkillProof keeps learning progress, official assessment results, and certificate eligibility separate so each achievement has a clear basis.",
              )}
            </p>
          </div>
          <div className="achievement-hero__seal" aria-hidden="true">
            <BadgeCheck size={42} />
            <strong>{tr("SkillProof")}</strong>
            <span>{tr("Trusted learning evidence")}</span>
          </div>
        </header>

        {error ? (
          <p className="learner-inline-error" role="alert">
            {error}
          </p>
        ) : null}
        <section className="learner-content-section">
          <div className="learner-content-section__heading">
            <div>
              <h2>{tr("Your completion evidence")}</h2>
              <p>
                {tr(
                  "Refresh a course to see whether its required lessons, quizzes, assignments and final assessment are complete.",
                )}
              </p>
            </div>
          </div>
          {loading ? (
            <div className="learner-state" role="status">
              {tr("Loading your learning evidence…")}
            </div>
          ) : enrollments.length === 0 ? (
            <div className="learner-empty">
              <BookOpen size={24} />
              <h3>{tr("There is nothing to evaluate yet.")}</h3>
              <p>
                {tr(
                  "Enroll in a course first. Your completion evidence grows from actual learning activity.",
                )}
              </p>
              <Button asChild>
                <Link to="/catalog">
                  {tr("Explore learning")}
                  <ArrowRight size={16} />
                </Link>
              </Button>
            </div>
          ) : (
            <div className="achievement-list">
              {enrollments.map((item) => {
                const result = evidence[item.id]
                const lessonPercent =
                  result && result.requiredLessons
                    ? Math.round((result.completedLessons / result.requiredLessons) * 100)
                    : null
                return (
                  <article className="achievement-row" key={item.id}>
                    <div className="achievement-row__top">
                      <span
                        className={`achievement-row__status${
                          result?.completed ? " is-complete" : ""
                        }`}
                      >
                        {result?.completed ? (
                          <CheckCircle2 size={18} />
                        ) : (
                          <CircleDashed size={18} />
                        )}
                      </span>
                      <div>
                        <strong>{item.title}</strong>
                        <small>
                          {tr("Published course version")}
                          {item.version_no}
                        </small>
                      </div>
                      <Button
                        variant="outline"
                        disabled={busyId === item.id}
                        onClick={() => void evaluate(item.id)}
                      >
                        {busyId === item.id
                          ? tr("Checking…")
                          : result
                            ? tr("Refresh")
                            : tr("Check progress")}
                      </Button>
                    </div>
                    {result ? (
                      <div className="achievement-row__evidence">
                        <div>
                          <span>{tr("Required lessons")}</span>
                          <strong>
                            {result.completedLessons} / {result.requiredLessons}
                          </strong>
                          <i>
                            <b style={{ width: `${lessonPercent ?? 0}%` }} />
                          </i>
                        </div>
                        <div>
                          <span>{tr("Required quizzes")}</span>
                          <strong>
                            {result.passedQuizzes} / {result.requiredQuizzes}
                          </strong>
                        </div>
                        <div>
                          <span>{tr("Required assignments")}</span>
                          <strong>{result.passedAssignments} / {result.requiredAssignments}</strong>
                        </div>
                        <div>
                          <span>{tr("Final assessment")}</span>
                          <strong>{result.passedFinalAssessments} / {result.finalAssessments}</strong>
                        </div>
                        <div className={result.completed ? "is-complete" : ""}>
                          <span>{tr("Completion")}</span>
                          <strong>
                            {result.completed ? tr("Requirements met") : tr("Still in progress")}
                          </strong>
                        </div>
                      </div>
                    ) : (
                      <p className="achievement-row__hint">
                        {tr(
                          "Check progress when you want a current, server-evaluated view of this path.",
                        )}
                      </p>
                    )}
                    <p className="achievement-row__hint">
                      {tr("Learning deadline")}: {result?.learningDeadlineAt ? date(result.learningDeadlineAt) : item.learning_deadline_at ? date(item.learning_deadline_at) : tr("No deadline")}
                      {item.certification_deadline_at && <> · {tr("Certification deadline")}: {date(item.certification_deadline_at)}</>}
                    </p>
                    {Number(item.certificate_price_minor ?? 0) > 0 && item.certification_program_id && (
                      <div className="achievement-row__certificate-fee">
                        <span>
                          {tr("Optional certificate fee")}: {Number(item.certificate_price_minor).toLocaleString("vi-VN")} ₫
                        </span>
                        {item.certificate_fee_paid ? (
                          <strong>{tr("Fee paid")}</strong>
                        ) : item.certificate_eligibility_status === "ELIGIBLE" ? (
                          <Button asChild variant="outline">
                            <Link to={`/checkout?type=CERTIFICATE&productId=${encodeURIComponent(item.course_version_id ?? item.version_id)}&title=${encodeURIComponent(tr("Certificate fee for {course}", { course: item.title }))}`}>
                              {tr("Pay certificate fee")}
                            </Link>
                          </Button>
                        ) : (
                          <small>{tr("Pay after the system confirms certificate eligibility.")}</small>
                        )}
                      </div>
                    )}
                  </article>
                )
              })}
            </div>
          )}
        </section>
        <section className="achievement-explainer">
          <ShieldCheck size={22} />
          <div>
            <h2>{tr("Completion is not the same as a certificate.")}</h2>
            <p>
              {tr(
                "Course completion follows required content and the learning deadline. Certification uses its own deadline and requires an approved organization program.",
              )}
            </p>
          </div>
        </section>
      </section>
    </LearnerShell>
  )
}
