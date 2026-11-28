import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { catalogApi } from "@/features/shared/course/api/catalogApi"
import { libraryApi } from "@/features/shared/library/api/libraryApi"
import { apiClient } from "@/api/client/apiClient"
import LearnerExploreLayout from "@/features/learner/discovery/components/LearnerExploreLayout"
import { ArrowRight, Award, BookOpen, CheckCircle2, ChevronRight, Flame, GraduationCap, MessageCircle, Search, Swords, Trophy } from "lucide-react"
import { useCallback, useEffect, useState } from "react"
import { Link, useNavigate } from "react-router-dom"
import "../styles/learner-home.css"
import { learningApi } from "@/features/learner/learning/api/learningApi"
import type { Enrollment } from "@/features/learner/learning/types/learning.types"

type Course = {
  id: string; versionId: string; versionNo: number; organizationId?: string | null
  slug: string; title: string; summary?: string | null; priceVnd: number; coverMediaAssetId?: string | null
  certificationProgramId?: string | null; domainTag?: string | null; difficulty?: string | null
  skills?: string[]; enrollmentCount?: number; averageRating?: number | null; reviewCount?: number
}
type Review = { review_id: string; course_id: string; course_title: string; rating: number; body: string; reply?: string | null; created_at: string; helpful_count: number }
type Certificate = { id: string; serial_number: string; program_name: string; issuer_name: string; learner_name: string; course_id: string; course_title: string; issued_at: string; expires_at?: string | null; transaction_hash: string; chain_id: number; contract_address: string; proof_confirmed_at: string }
type Resource = { id: string; title: string; summary: string; priceVnd: number }
type Home = { generatedAt: string; taxonomy: { domains: { id: string; code: string; name: string }[]; skills: { id: string; domain_id: string; code: string; name: string }[] }; newCourses: Course[]; freeCourses: Course[]; paidCourses: Course[]; popularCourses: Course[]; communityPractices: Record<string, unknown>[]; leaderboard: { learnerId: string; displayName: string; points: number; standing: number; active: boolean }[]; recentReviews: Review[]; recentCertificates: Certificate[] }

const emptyHome: Home = { generatedAt: "", taxonomy: { domains: [], skills: [] }, newCourses: [], freeCourses: [], paidCourses: [], popularCourses: [], communityPractices: [], leaderboard: [], recentReviews: [], recentCertificates: [] }

export default function LearnerHomePage() {
  useUiLocale()
  const navigate = useNavigate()
  const [home, setHome] = useState<Home>(emptyHome)
  const [resources, setResources] = useState<Resource[]>([])
  const [enrollments, setEnrollments] = useState<Enrollment[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(false)
  const [certificate, setCertificate] = useState<Certificate | null>(null)
  const [section, setSection] = useState<"new" | "popular">("new")

  const load = useCallback(async () => {
    setLoading(true); setError(false)
    try {
      const [courseRows, resourceRows, practiceRows, myEnrollments] = await Promise.all([
        catalogApi.list(0),
        libraryApi.list("").catch(() => []),
        apiClient.get<Array<Record<string, unknown>>>("/community/content?limit=6").catch(() => []),
        learningApi.mine().catch(() => []),
      ])
      const courses: Course[] = courseRows.map((course) => ({
        id: course.id, versionId: course.versionId, versionNo: course.versionNo,
        organizationId: course.organizationId, slug: course.slug, title: course.title,
        summary: course.summary, priceVnd: course.priceVnd, coverMediaAssetId: course.coverMediaAssetId,
        certificationProgramId: course.certificationProgramId, difficulty: course.difficulty,
        skills: course.skills,
      }))
      const resources: Resource[] = resourceRows.map((resource) => ({ id: resource.id, title: resource.title, summary: resource.summary, priceVnd: resource.priceVnd }))
      setHome({ ...emptyHome, newCourses: courses, freeCourses: courses.filter((course) => course.priceVnd === 0), paidCourses: courses.filter((course) => course.priceVnd > 0), communityPractices: practiceRows })
      setResources(resources); setEnrollments(myEnrollments)
    }
    catch { setError(true) }
    finally { setLoading(false) }
  }, [])
  useEffect(() => { void load() }, [load])

  const courses = section === "new" ? home.newCourses : home.popularCourses
  return <LearnerExploreLayout>
    <div className="learner-home">
      <section className="learner-welcome">
        <div className="learner-welcome__copy">
          <span className="learner-eyebrow"><span className="learner-live-dot" />{tr("LEARN SOMETHING REAL")}</span>
          <h1>{tr("Điều gì đáng học hôm nay?")}</h1>
          <p>{tr("Khám phá khóa học, luyện tập cùng cộng đồng và ghi nhận từng bước tiến của bạn.")}</p>
          <form className="learner-home-search" onSubmit={(event) => { event.preventDefault(); const data = new FormData(event.currentTarget); const q = String(data.get("q") ?? "").trim(); navigate(`/catalog${q ? `?query=${encodeURIComponent(q)}` : ""}`) }}>
            <Search size={20} /><input name="q" placeholder={tr("Tìm khóa học, kỹ năng hoặc chủ đề...")} /><button type="submit">{tr("Khám phá")} <ArrowRight size={16}/></button>
          </form>
          <div className="learner-trending"><span>{tr("Lĩnh vực")}</span>{home.taxonomy.domains.slice(0, 5).map((tag) => <button key={tag.id} onClick={() => navigate(`/catalog?domain=${encodeURIComponent(tag.code)}`)}>{tag.name}</button>)}{home.taxonomy.domains.length === 0 && !loading && <span>{tr("Chưa có lĩnh vực công khai")}</span>}</div>
        </div>
        <div className="learner-welcome__art" aria-hidden="true"><div className="learner-art-orbit learner-art-orbit--one"/><div className="learner-art-orbit learner-art-orbit--two"/><div className="learner-art-badge"><GraduationCap size={72}/><span>SP</span></div><div className="learner-art-chip"><Trophy size={17}/>{tr("Mỗi bước tiến đều đáng giá")}</div></div>
      </section>

      {error && <div className="learner-inline-alert" role="alert"><span>{tr("Không tải được dữ liệu khám phá.")}</span><button onClick={() => void load()}>{tr("Thử lại")}</button></div>}
      {loading && <div className="learner-loading-grid" aria-label={tr("Đang tải nội dung")}>{[1,2,3].map((x)=><div className="learner-skeleton" key={x}/>)}</div>}

      {enrollments.some((item) => item.status === "ACTIVE") && <section className="learner-continue"><header><div><span className="learner-eyebrow">{tr("TIẾP TỤC HỌC")}</span><h2>{tr("Bạn đang học dở")}</h2></div><Link to="/app/learning">{tr("Không gian học tập")} <ArrowRight size={15}/></Link></header><div className="learner-continue__items">{enrollments.filter((item)=>item.status==="ACTIVE").slice(0,3).map((item)=><Link key={item.id} to={`/app/learning/${item.id}`}><span><BookOpen size={18}/></span><strong>{item.title}</strong><small>{tr("Phiên bản {version}",{version:item.version_no})}</small><ArrowRight size={15}/></Link>)}</div></section>}

      <div className="learner-home-columns">
        <main className="learner-home-main">
          <section className="learner-section">
            <header className="learner-section-heading"><div><span className="learner-eyebrow">{tr("HỌC TẬP")}</span><h2>{tr("Bắt đầu với một khóa học")}</h2><p>{tr("Nội dung đang mở trên SkillProof, gắn với phiên bản khóa học cụ thể.")}</p></div><Link to="/catalog">{tr("Tất cả khóa học")} <ArrowRight size={16}/></Link></header>
            <div className="learner-tabs" role="tablist"><button role="tab" aria-selected={section === "new"} className={section === "new" ? "is-active" : ""} onClick={() => setSection("new")}>{tr("Mới cập nhật")}</button><button role="tab" aria-selected={section === "popular"} className={section === "popular" ? "is-active" : ""} onClick={() => setSection("popular")}><Flame size={15}/>{tr("Phổ biến · đăng ký")}</button></div>
            <div className="learner-course-grid">{courses.map((course) => <CourseTile key={course.versionId} course={course}/>)}</div>
            {!loading && !error && courses.length === 0 && <EmptyState title={tr("Chưa có khóa học công khai")} detail={tr("Khi tổ chức xuất bản khóa học, nội dung sẽ xuất hiện tại đây.")} />}
          </section>
          <section className="learner-section learner-section--split">
            <div><header className="learner-section-heading"><div><span className="learner-eyebrow">{tr("HỌC MIỄN PHÍ")}</span><h2>{tr("Bắt đầu không mất phí")}</h2></div><Link to="/catalog?priceType=FREE">{tr("Xem thêm")} <ArrowRight size={16}/></Link></header><div className="learner-mini-list">{home.freeCourses.slice(0,3).map(c=><MiniCourse key={c.versionId} course={c}/>)}</div>{!loading&&home.freeCourses.length===0&&<p className="learner-muted">{tr("Chưa có khóa học miễn phí.")}</p>}</div>
            <div><header className="learner-section-heading"><div><span className="learner-eyebrow">{tr("ĐẦU TƯ CHO KỸ NĂNG")}</span><h2>{tr("Khóa học trả phí")}</h2></div><Link to="/catalog?priceType=PAID">{tr("Xem thêm")} <ArrowRight size={16}/></Link></header><div className="learner-mini-list">{home.paidCourses.slice(0,3).map(c=><MiniCourse key={c.versionId} course={c}/>)}</div>{!loading&&home.paidCourses.length===0&&<p className="learner-muted">{tr("Chưa có khóa học trả phí.")}</p>}</div>
          </section>
          <section className="learner-section"><header className="learner-section-heading"><div><span className="learner-eyebrow">{tr("LUYỆN TẬP CÙNG CỘNG ĐỒNG")}</span><h2>{tr("Thử sức với kiến thức của bạn")}</h2><p>{tr("Các bộ luyện tập đã được chia sẻ và mở cho cộng đồng.")}</p></div><Link to="/practice">{tr("Đến khu luyện tập")} <ArrowRight size={16}/></Link></header><div className="learner-practice-grid">{home.communityPractices.slice(0,3).map((item,index)=><article className="learner-practice-card" key={String(item.id ?? index)}><div className="learner-practice-card__icon"><BookOpen size={19}/></div><span>{String(item.domainTag ?? item.domain ?? tr("Cộng đồng"))}</span><h3>{String(item.title ?? item.name ?? tr("Bộ luyện tập cộng đồng"))}</h3><p>{String(item.description ?? item.summary ?? tr("Mở bộ câu hỏi để luyện tập và củng cố kiến thức."))}</p><Link to="/app/community">{tr("Bắt đầu luyện tập")} <ChevronRight size={15}/></Link></article>)}</div>{!loading&&home.communityPractices.length===0&&<EmptyState title={tr("Chưa có bộ luyện tập công khai")} detail={tr("Nội dung luyện tập cộng đồng sẽ xuất hiện khi được xuất bản.")} />}</section>
          <section className="learner-section"><header className="learner-section-heading"><div><span className="learner-eyebrow">{tr("CHỨNG MINH NĂNG LỰC")}</span><h2>{tr("Chứng chỉ đã phát hành")}</h2><p>{tr("Chỉ hiển thị chứng chỉ công khai có proof on-chain đã xác nhận.")}</p></div><Link to="/credentials">{tr("Khám phá chứng chỉ")} <ArrowRight size={16}/></Link></header><div className="learner-certificate-row">{home.recentCertificates.slice(0,3).map((item)=><button className="learner-certificate-card" key={item.id} onClick={()=>setCertificate(item)}><span className="learner-certificate-seal"><Award size={25}/></span><span className="learner-certificate-copy"><strong>{item.program_name}</strong><small>{item.course_title}</small><small>{tr("Cấp bởi {issuer}",{issuer:item.issuer_name})}</small></span><CheckCircle2 size={18} className="learner-verified"/></button>)}</div>{!loading&&home.recentCertificates.length===0&&<EmptyState title={tr("Chưa có chứng chỉ công khai")} detail={tr("Chứng chỉ sẽ xuất hiện khi learner bật chia sẻ và giao dịch on-chain được xác nhận.")} />}</section>
          <section className="learner-section"><header className="learner-section-heading"><div><span className="learner-eyebrow">{tr("TÀI NGUYÊN")}</span><h2>{tr("Học liệu mới từ cộng đồng")}</h2></div><Link to="/resources">{tr("Xem học liệu")} <ArrowRight size={16}/></Link></header>{resources.length>0?<div className="learner-resource-grid">{resources.map(resource=><Link key={resource.id} className="learner-resource-card" to={`/resources/${resource.id}`}><span className="learner-resource-icon"><BookOpen size={21}/></span><span><strong>{resource.title}</strong><small>{resource.summary}</small></span><b>{resource.priceVnd===0?tr("Miễn phí"):`${resource.priceVnd.toLocaleString("vi-VN")} ₫`}</b></Link>)}</div>:!loading?<EmptyState title={tr("Chưa có học liệu công khai")} detail={tr("Tài nguyên sẽ xuất hiện khi được tổ chức xuất bản và duyệt.")}/>:<div className="learner-resource-prompt"><div><LibraryIcon/><strong>{tr("Tài nguyên được duyệt và chia sẻ")}</strong><p>{tr("Tìm bài viết, tài liệu và nội dung hỗ trợ việc học.")}</p></div><Link to="/resources">{tr("Mở thư viện")} <ArrowRight size={16}/></Link></div>}</section>
        </main>

        <aside className="learner-home-rail">
          <section className="learner-rail-card learner-leaderboard"><header><div className="learner-rail-icon"><Trophy size={19}/></div><div><span className="learner-eyebrow">{tr("ĐÓNG GÓP & HOẠT ĐỘNG")}</span><h2>{tr("Bảng xếp hạng")}</h2></div></header><p className="learner-rail-note">{tr("Điểm ghi nhận đóng góp và mức độ tham gia trên nền tảng.")}</p>{home.leaderboard.slice(0,5).map((person,index)=><div className="learner-rank-row" key={person.learnerId}><span className={`learner-rank learner-rank--${index+1}`}>{person.standing || index+1}</span><span className="learner-rank-name"><strong>{person.displayName}</strong><small>{person.active ? tr("Đang hoạt động") : tr("Ít hoạt động gần đây")}</small></span><b>{person.points.toLocaleString()} <small>{tr("điểm")}</small></b></div>)}{!loading&&home.leaderboard.length===0&&<p className="learner-muted">{tr("Bảng xếp hạng chưa có dữ liệu.")}</p>}<Link className="learner-rail-link" to="/app/leaderboard">{tr("Xem bảng xếp hạng")} <ArrowRight size={15}/></Link></section>
          <section className="learner-rail-card learner-battle-card"><div className="learner-battle-orb"><Swords size={27}/></div><span className="learner-eyebrow">{tr("THI ĐẤU THỜI GIAN THỰC")}</span><h2>{tr("Sẵn sàng vào trận?")}</h2><p>{tr("Ghép trận theo lĩnh vực, thử sức trực tiếp và ghi điểm khi chiến thắng.")}</p><Link to="/app/challenge">{tr("Vào đấu trường")} <ArrowRight size={16}/></Link></section>
          <section className="learner-rail-card"><header><div className="learner-rail-icon learner-rail-icon--pink"><MessageCircle size={19}/></div><div><span className="learner-eyebrow">{tr("TIẾNG NÓI CỘNG ĐỒNG")}</span><h2>{tr("Review mới nhất")}</h2></div></header><div className="learner-review-list">{home.recentReviews.slice(0,4).map((review)=><article className="learner-review" key={review.review_id}><div className="learner-review-stars">{"★".repeat(Math.min(5,Math.max(0,review.rating)))}<span>{review.rating.toFixed(1)}</span></div><p>{review.body}</p><Link to={`/catalog/${review.course_id}`}>{review.course_title} <ChevronRight size={13}/></Link>{review.helpful_count>0&&<small>{review.helpful_count} {tr("hữu ích")}</small>}</article>)}</div>{!loading&&home.recentReviews.length===0&&<p className="learner-muted">{tr("Review đã xác minh sẽ xuất hiện tại đây.")}</p>}<Link className="learner-rail-link" to="/catalog">{tr("Đọc review khóa học")} <ArrowRight size={15}/></Link></section>
          <div className="learner-rail-footnote">{tr("Tiến độ học tập được lưu theo đúng phiên bản khóa học bạn đã đăng ký.")}</div>
        </aside>
      </div>
    </div>
    {certificate && <CertificateDialog certificate={certificate} onClose={()=>setCertificate(null)}/>}
  </LearnerExploreLayout>
}

function CourseTile({course:c}:{course:Course}) { return <article className="learner-course-card"><Link className="learner-course-cover" to={`/catalog/${c.id}`}><span>{c.domainTag || c.skills?.[0] || tr("Khóa học")}</span></Link><div className="learner-course-card__body"><div className="learner-course-meta"><span>{c.difficulty || tr("Mọi cấp độ")}</span><b>{c.priceVnd===0?tr("Miễn phí"):`${Number(c.priceVnd).toLocaleString()} ₫`}</b></div><h3><Link to={`/catalog/${c.id}`}>{c.title}</Link></h3><p>{c.summary || tr("Khám phá nội dung khóa học và lộ trình học tập.")}</p><div className="learner-course-stats"><span>{tr("Đăng ký qua phiên bản khóa học")}</span><span><GraduationCap size={14}/>{c.versionNo}</span></div><div className="learner-tags">{c.skills?.slice(0,2).map(tag=><span key={tag}>{tag}</span>)}{c.certificationProgramId&&<span className="is-cert">{tr("Có chứng chỉ")}</span>}</div></div></article> }
function MiniCourse({course:c}:{course:Course}) {return <Link className="learner-mini-course" to={`/catalog/${c.id}`}><span className="learner-mini-course__book"><BookOpen size={17}/></span><span><strong>{c.title}</strong><small>{c.domainTag || c.skills?.[0] || tr("Course")} · {c.enrollmentCount ?? 0} {tr("đăng ký")}</small></span><b>{c.priceVnd===0?tr("Free"):`${Number(c.priceVnd).toLocaleString()} ₫`}</b></Link>}
function EmptyState({title,detail}:{title:string;detail:string}) {return <div className="learner-empty"><span><BookOpen size={20}/></span><strong>{title}</strong><p>{detail}</p></div>}
function CertificateDialog({certificate:c,onClose}:{certificate:Certificate;onClose:()=>void}) {useEffect(()=>{const onKey=(e:KeyboardEvent)=>e.key==="Escape"&&onClose();window.addEventListener("keydown",onKey);return()=>window.removeEventListener("keydown",onKey)},[onClose]);return <div className="learner-modal-backdrop" onMouseDown={(e)=>{if(e.target===e.currentTarget)onClose()}}><section className="learner-certificate-modal" role="dialog" aria-modal="true" aria-labelledby="certificate-title"><button className="learner-modal-close" onClick={onClose} aria-label={tr("Đóng")}>×</button><span className="learner-certificate-seal learner-certificate-seal--large"><Award size={34}/></span><span className="learner-eyebrow">{tr("CHỨNG CHỈ ĐÃ XÁC MINH")}</span><h2 id="certificate-title">{c.program_name}</h2><p>{tr("Khóa học liên quan")}: <Link to={`/catalog/${c.course_id}`} onClick={onClose}>{c.course_title}</Link></p><dl><div><dt>{tr("Người nhận")}</dt><dd>{c.learner_name}</dd></div><div><dt>{tr("Đơn vị cấp")}</dt><dd>{c.issuer_name}</dd></div><div><dt>{tr("Mã chứng chỉ")}</dt><dd>{c.serial_number}</dd></div><div><dt>{tr("Chain ID")}</dt><dd>{c.chain_id}</dd></div><div><dt>{tr("Transaction")}</dt><dd className="learner-hash">{c.transaction_hash}</dd></div><div><dt>{tr("Contract")}</dt><dd className="learner-hash">{c.contract_address}</dd></div></dl><div className="learner-proof-confirmed"><CheckCircle2 size={17}/>{tr("Giao dịch cấp chứng chỉ đã được xác nhận on-chain")}</div></section></div>}
function LibraryIcon(){return <span className="learner-resource-icon"><BookOpen size={22}/></span>}
