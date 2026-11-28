import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import Pagination from "@/components/ui/Pagination"
import Input from "@/components/ui/Input"
import { useState, useCallback, useEffect } from "react"
import { Link, useSearchParams } from "react-router-dom"
import PublicHeader from "@/layouts/PublicHeader"
import PublicFooter from "@/layouts/PublicFooter"
import { useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { useMarketingEvent } from "@/features/shared/analytics/hooks/useMarketingEvent"
import Button from "@/components/ui/Button"
import { mediaApi } from "@/features/shared/media/api/mediaApi"
import { catalogApi } from "../../../../shared/course/api/catalogApi"
import type { CatalogCourse } from "../../../../shared/course/types/catalog.types"
import "@/features/shared/organization/styles/organizer.css"
import "../../../../shared/course/styles/course-discovery.css"

export default function CourseCatalogPage() {
  useUiLocale()
  const [params] = useSearchParams()
  const [page, setPage] = useState(0)
  const [query, setQuery] = useState(() => params.get("query") ?? params.get("search") ?? "")
  const remote = useRemote(
    useCallback(
      () => catalogApi.search(query, "", "", page),
      [query, page],
    ),
  )
  useEffect(() => {
    setQuery(params.get("query") ?? params.get("search") ?? "")
    setPage(0)
  }, [params])
  function changeFilter(update: () => void) {
    update()
    setPage(0)
  }
  return (
    <>
      <PublicHeader />
      <main className="sporg course-discovery">
        <header className="course-discovery__hero">
          <span>{tr("SKILLPROOF CATALOG")}</span>
          <h1>{tr("Khóa học mở ra điều mới")}</h1>
          <p>
            {tr(
              "Chọn nội dung phù hợp, xem đánh giá từ người học và bắt đầu theo phiên bản khóa học đang được xuất bản.",
            )}
          </p>
          <div className="course-discovery__count">
            {remote.data
              ? tr("{count} khóa học trên trang này", { count: remote.data.content.length })
              : tr("Khám phá nội dung được xuất bản")}
          </div>
        </header>
        <section className="course-discovery__filters" aria-label={tr("Bộ lọc khóa học")}>
          <Input
            label={tr("Tìm khóa học")}
            value={query}
            onChange={(e) => changeFilter(() => setQuery(e.target.value))}
          />
        </section>
        <RemoteState {...remote} retry={remote.reload} />
        <div className="course-discovery__grid">
          {remote.data?.content.map((course) => (
            <CatalogCard key={course.versionId} course={course} />
          ))}
        </div>
        {!remote.loading && remote.data?.content.length === 0 && (
          <div className="course-discovery__empty">
            <strong>{tr("Không tìm thấy khóa học phù hợp")}</strong>
            <p>{tr("Thử đổi từ khóa hoặc bỏ bớt bộ lọc để xem nội dung khác.")}</p>
            <Button
              variant="outline"
              onClick={() => {
                setQuery("")
                setPage(0)
              }}
            >
              {tr("Xóa bộ lọc")}
            </Button>
          </div>
        )}
        {remote.data && (
          <Pagination {...remote.data} page={page} busy={remote.loading} onChange={setPage} />
        )}
      </main>
      <PublicFooter />
    </>
  )
}
function CatalogCard({ course: c }: { course: CatalogCourse }) {
  useUiLocale()
  const [cover, setCover] = useState("")
  useEffect(() => {
    let active = true
    setCover("")
    if (c.coverMediaAssetId) void mediaApi.playback(c.coverMediaAssetId).then((value) => { if (active) setCover(value.url) }).catch(() => {})
    return () => { active = false }
  }, [c.coverMediaAssetId])
  const impression = useMarketingEvent(c.organizationId ?? undefined, c.versionId, "IMPRESSION")
  return (
    <article ref={impression} className="course-discovery-card">
      <Link className="course-discovery-card__cover" to={`/catalog/${c.id}`}>
        {cover && <img src={cover} alt="" onError={(e) => { e.currentTarget.style.display = "none" }} />}
        <span>{c.domainTag || c.skills?.[0] || tr("Khóa học")}</span>
      </Link>
      <div className="course-discovery-card__body">
        <div className="course-discovery-card__top">
          <span>
            {tr("Phiên bản {version}", { version: c.versionNo })} ·{" "}
            {c.difficulty || tr("Mọi cấp độ")}
          </span>
          <b>
            {c.priceVnd === 0 ? tr("Miễn phí") : `${Number(c.priceVnd).toLocaleString("vi-VN")} ₫`}
          </b>
        </div>
        <h2>
          <Link to={`/catalog/${c.id}`}>{c.title}</Link>
        </h2>
        <p>{c.summary}</p>
        <div className="course-discovery-card__stats">
          <span
            className="course-card-rating"
            aria-label={tr("Rating: {rating} from {reviews} reviews", {
              rating: c.averageRating?.toFixed(1) ?? tr("No ratings"),
              reviews: c.reviewCount ?? 0,
            })}
          >
            <span aria-hidden="true">
              {Array.from({ length: 5 }, (_, i) => (
                <span className={i < Math.round(c.averageRating ?? 0) ? "is-filled" : ""} key={i}>
                  ★
                </span>
              ))}
            </span>
            <small>
              {c.averageRating == null ? tr("Chưa có đánh giá") : c.averageRating.toFixed(1)} ·{" "}
              {c.reviewCount ?? 0}
            </small>
          </span>
          <span>
            {Number(c.enrollmentCount ?? 0).toLocaleString()} {tr("lượt đăng ký")}
          </span>
        </div>
        <div className="course-discovery-card__tags">
          {c.skills?.slice(0, 3).map((skill) => (
            <span key={skill}>{skill}</span>
          ))}
          {c.certificationProgramId && (
            <span className="is-cert">{tr("Có chương trình chứng chỉ")}</span>
          )}
        </div>
        <Button asChild variant="outline">
          <Link to={`/catalog/${c.id}`}>{tr("Xem khóa học")}</Link>
        </Button>
      </div>
    </article>
  )
}
