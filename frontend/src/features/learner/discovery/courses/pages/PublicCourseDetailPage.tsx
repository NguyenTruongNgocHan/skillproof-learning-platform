import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useCallback, useEffect, useState } from "react"
import { Link, useParams, useNavigate } from "react-router-dom"
import { ArrowLeft, BookOpen, CheckCircle2, Clock3, GraduationCap, Star } from "lucide-react"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { useMarketingEvent } from "@/features/shared/analytics/hooks/useMarketingEvent"
import { CourseFeedbackPanel } from "@/features/shared/course/components/CourseFeedbackPanel"
import Button from "@/components/ui/Button"
import { catalogApi } from "../../../../shared/course/api/catalogApi"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import { PublicCoursePreview } from "../../../../shared/course/components/PublicCoursePreview"
import "@/features/shared/organization/styles/organizer.css"
import "../../../../shared/course/styles/course-detail.css"

export default function PublicCourseDetailPage() {
  useUiLocale()
  const { id = "" } = useParams()
  const navigate = useNavigate()
  const { user } = useAuth()
  const detail = useRemote(useCallback(() => catalogApi.detail(id), [id]))
  const syllabus = useRemote(
    useCallback(
      () => (detail.data?.versionId ? catalogApi.syllabus(detail.data.versionId) : Promise.resolve([])),
      [detail.data?.versionId],
    ),
  )
  const action = useAction()
  useMarketingEvent(detail.data?.organizationId ?? undefined, detail.data?.versionId, "DETAIL_VIEW")
  const course = detail.data
  const [coverUrl, setCoverUrl] = useState("")
  useEffect(() => {
    let active = true
    setCoverUrl("")
    if (course?.coverMediaAssetId) void mediaApi.playback(course.coverMediaAssetId).then((item) => { if (active) setCoverUrl(item.url) }).catch(() => {})
    return () => { active = false }
  }, [course?.coverMediaAssetId])
  const moduleCount = syllabus.data?.length ?? 0
  const lessonCount = syllabus.data?.reduce((sum, module) => sum + module.lessons.length, 0) ?? 0
  return (
    <>
      <PublicHeader />
      <main className="course-detail sporg">
        <Link className="course-detail__back" to="/catalog">
          <ArrowLeft size={16} />
          {tr("Course catalog")}
        </Link>
        <RemoteState {...detail} retry={detail.reload} />
        <ActionNotice {...action} />
        {course && (
          <>
            <section className="course-detail__hero">
              <div className="course-detail__hero-copy">
                <div className="course-detail__breadcrumbs">
                  <span>{course.domainTag || tr("Course")}</span>
                  <span>·</span>
                  <span>{course.difficulty || tr("All levels")}</span>
                  <span>·</span>
                  <span>{tr("Version {version}", { version: course.versionNo })}</span>
                </div>
                <h1>{course.title}</h1>
                <p className="course-detail__summary">{course.summary}</p>
                <div
                  className="course-detail__rating"
                  aria-label={tr("Rating: {rating} from {reviews} reviews", {
                    rating: course.averageRating?.toFixed(1) ?? tr("No ratings"),
                    reviews: course.reviewCount ?? 0,
                  })}
                >
                  <span className="course-detail__rating-stars" aria-hidden="true">
                    {Array.from({ length: 5 }, (_, index) => (
                      <Star
                        key={index}
                        size={16}
                        fill={
                          index < Math.round(course.averageRating ?? 0) ? "currentColor" : "none"
                        }
                      />
                    ))}
                  </span>
                  <strong>{course.averageRating?.toFixed(1) ?? tr("No ratings")}</strong>
                  <a href="#course-reviews">
                    {tr("{count} verified reviews", { count: course.reviewCount ?? 0 })}
                  </a>
                  <span>{tr("{count} enrollments", { count: course.enrollmentCount ?? 0 })}</span>
                </div>
                {course.organizationId && (
                  <p className="course-detail__issuer">
                    {tr("Published by")}{" "}
                    <Link to={`/organizations/${course.organizationId}`}>
                      {tr("View issuing organization")}
                    </Link>
                  </p>
                )}
                <div className="course-detail__tags">
                  {course.domainTag && <span>{course.domainTag}</span>}
                  {course.skills?.map((skill) => (
                    <span key={skill}>{skill}</span>
                  ))}
                </div>
              </div>
              <div className="course-detail__cover">
                {coverUrl && <img src={coverUrl} alt="" onError={(event) => { event.currentTarget.style.display = "none" }} />}
                <div className="course-detail__cover-fallback">
                  <GraduationCap size={48} />
                  <span>{course.domainTag || tr("SkillProof course")}</span>
                </div>
              </div>
            </section>

            <div className="course-detail__layout">
              <div className="course-detail__main-column">
                <section className="course-detail__panel course-detail__outcomes">
                  <div className="course-detail__panel-heading">
                    <div>
                      <p className="course-detail__eyebrow">{tr("At a glance")}</p>
                      <h2>{tr("What you'll learn")}</h2>
                    </div>
                  </div>
                  <div className="course-detail__facts">
                    <span>
                      <BookOpen size={17} />
                      {tr("{modules} modules", { modules: moduleCount })}
                    </span>
                    <span>
                      <CheckCircle2 size={17} />
                      {tr("{lessons} lessons", { lessons: lessonCount })}
                    </span>
                    <span>
                      <Clock3 size={17} />
                      {course.difficulty || tr("Self-paced")}
                    </span>
                  </div>
                  {course.prerequisiteText && (
                    <p className="course-detail__prerequisite">
                      <strong>{tr("Prerequisites")}: </strong>
                      {course.prerequisiteText}
                    </p>
                  )}
                </section>

                <section className="course-detail__panel course-detail__curriculum">
                  <div className="course-detail__panel-heading">
                    <div>
                      <p className="course-detail__eyebrow">{tr("Course structure")}</p>
                      <h2>{tr("Course content")}</h2>
                      <small>
                        {tr("{modules} modules · {lessons} lessons", {
                          modules: moduleCount,
                          lessons: lessonCount,
                        })}
                      </small>
                    </div>
                  </div>
                  <RemoteState {...syllabus} retry={syllabus.reload} />
                  {syllabus.data?.length === 0 && (
                    <div className="course-detail__empty">
                      {tr("The course outline will be available soon.")}
                    </div>
                  )}
                  <div className="course-detail__module-list">
                    {syllabus.data?.map((module) => (
                      <details className="course-detail__module" key={module.id}>
                        <summary>
                          <span className="course-detail__module-number">
                            {String(module.position).padStart(2, "0")}
                          </span>
                          <span className="course-detail__module-title">
                            <strong>{module.title}</strong>
                            <small>{tr("{count} lessons", { count: module.lessons.length })}</small>
                          </span>
                          <span className="course-detail__module-chevron">⌄</span>
                        </summary>
                        <ol>
                          {module.lessons.map((lesson) => (
                            <li key={lesson.id}>
                              <span>
                                <PlayIcon />
                                {lesson.title}
                              </span>
                              <small>
                                {tr("Lesson {position}", { position: lesson.position })}
                              </small>
                            </li>
                          ))}
                        </ol>
                      </details>
                    ))}
                  </div>
                  <p className="course-detail__version-note">
                    {tr(
                      "Enrollment is pinned to a course version. Your progress follows this published version.",
                    )}
                  </p>
                </section>

                <PublicCoursePreview courseId={id} versionId={course.versionId} />
                <section id="course-reviews" className="course-detail__panel">
                  <div className="course-detail__panel-heading">
                    <div>
                      <p className="course-detail__eyebrow">{tr("Learner voices")}</p>
                      <h2>{tr("Reviews")}</h2>
                    </div>
                    <div className="course-detail__rating-summary">
                      <Star size={17} fill="currentColor" />
                      <strong>{course.averageRating?.toFixed(1) ?? "—"}</strong>
                      <span>{tr("{count} reviews", { count: course.reviewCount ?? 0 })}</span>
                    </div>
                  </div>
                  <CourseFeedbackPanel courseId={course.id} />
                </section>
              </div>

              <aside className="course-detail__enroll-card">
                <div className="course-detail__price">
                  {course.priceVnd === 0
                    ? tr("Free")
                    : `${Number(course.priceVnd).toLocaleString("vi-VN")} ₫`}
                </div>
                <p>
                  {course.priceVnd === 0
                    ? tr("Full course access at no cost")
                    : tr("One-time course access")}
                </p>
                {!user ? (
                  <Button asChild className="course-detail__cta">
                    <Link to="/login">{tr("Sign in to enroll")}</Link>
                  </Button>
                ) : user.role === "LEARNER" || user.role === "ORGANIZER" ? (
                  <Button
                    className="course-detail__cta"
                    disabled={action.busy}
                    onClick={() =>
                      void action.run(async () => {
                        const enrollment = await catalogApi.enroll(course.id, course.versionId)
                        navigate(`/app/learning/${enrollment.enrollmentId}`)
                      }, tr("Enrollment ready."))
                    }
                  >
                    {tr("Start learning")}
                  </Button>
                ) : (
                  <p className="course-detail__role-note">
                    {tr("Use the organizer studio to preview your own content.")}
                  </p>
                )}
                {course.priceVnd > 0 && (user?.role === "LEARNER" || user?.role === "ORGANIZER") && (
                  <Button asChild variant="outline" className="course-detail__cta-secondary">
                    <Link to={`/checkout?type=COURSE&productId=${course.versionId}`}>
                      {tr("Purchase learning access")}
                    </Link>
                  </Button>
                )}
                <ul className="course-detail__included">
                  <li>
                    <CheckCircle2 size={15} />
                    {tr("Versioned course curriculum")}
                  </li>
                  <li>
                    <CheckCircle2 size={15} />
                    {tr("Progress tracking")}
                  </li>
                  <li>
                    <CheckCircle2 size={15} />
                    {course.certificationProgramId
                      ? tr("Certification program available")
                      : tr("Self-paced learning")}
                  </li>
                </ul>
                {course.certificationProgramId && (
                  <div className="course-detail__certification">
                    <strong>{tr("Certification participation")}</strong>
                    <span>
                      {course.certificationPriceVnd === 0
                        ? tr("Included")
                        : `${Number(course.certificationPriceVnd).toLocaleString("vi-VN")} ₫`}
                    </span>
                    <small>
                      {tr(
                        "The optional certificate fee is payable after the system confirms eligibility. Issuance also requires issuer approval.",
                      )}
                    </small>
                  </div>
                )}
              </aside>
            </div>
          </>
        )}
      </main>
      <PublicFooter />
    </>
  )
}

function PlayIcon() {
  return (
    <span className="course-detail__play-icon" aria-hidden="true">
      ▶
    </span>
  )
}
