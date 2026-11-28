import { useCallback, useEffect, useState, type FormEvent } from "react"
import { Flag, MessageCircle, Pencil, Reply, Star, Trash2 } from "lucide-react"
import { t as tr, date } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { courseFeedbackApi, type CourseComment, type CourseFeedback } from "../api/courseFeedbackApi"
import Button from "@/components/ui/Button"
import "../styles/course-feedback.css"

type ReportTarget = { type: "COURSE" | "REVIEW" | "COMMENT"; id?: string } | null

export function CourseFeedbackPanel({ courseId }: { courseId: string }) {
  const { user } = useAuth()
  const [data, setData] = useState<CourseFeedback | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState("")
  const [busy, setBusy] = useState(false)
  const [reviewRating, setReviewRating] = useState(5)
  const [reviewBody, setReviewBody] = useState("")
  const [editingReview, setEditingReview] = useState(false)
  const [commentBody, setCommentBody] = useState("")
  const [replyTo, setReplyTo] = useState<CourseComment | null>(null)
  const [editingComment, setEditingComment] = useState<string | null>(null)
  const [editingBody, setEditingBody] = useState("")
  const [reportTarget, setReportTarget] = useState<ReportTarget>(null)
  const [reportReason, setReportReason] = useState("SPAM")
  const [reportDetails, setReportDetails] = useState("")
  const [notice, setNotice] = useState("")

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const result = await courseFeedbackApi.get(courseId)
      setData(result)
      if (result.myReview) {
        setReviewRating(result.myReview.rating)
        setReviewBody(result.myReview.body ?? "")
      }
      setError("")
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể tải đánh giá khóa học."))
    } finally {
      setLoading(false)
    }
  }, [courseId])
  useEffect(() => { void load() }, [load])

  async function saveReview(event: FormEvent) {
    event.preventDefault()
    if (!user || !data?.canParticipate || busy) return
    setBusy(true); setError(""); setNotice("")
    try {
      if (data.myReview) await courseFeedbackApi.updateReview(data.myReview.id, reviewRating, reviewBody.trim())
      else await courseFeedbackApi.createReview(courseId, reviewRating, reviewBody.trim())
      setEditingReview(false)
      setNotice(tr("Đánh giá của bạn đã được lưu."))
      await load()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể lưu đánh giá."))
    } finally { setBusy(false) }
  }

  async function deleteReview() {
    if (!data?.myReview || busy || !window.confirm(tr("Xóa đánh giá này? Bạn có thể gửi đánh giá mới sau đó."))) return
    setBusy(true); setError("")
    try {
      await courseFeedbackApi.deleteReview(data.myReview.id)
      setReviewRating(5); setReviewBody(""); setEditingReview(false)
      setNotice(tr("Đánh giá đã được xóa.")); await load()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể xóa đánh giá."))
    } finally { setBusy(false) }
  }

  async function postComment(event: FormEvent) {
    event.preventDefault()
    if (!user || !data?.canParticipate || busy || !commentBody.trim()) return
    setBusy(true); setError("")
    try {
      await courseFeedbackApi.createComment(courseId, commentBody.trim(), replyTo?.id)
      setCommentBody(""); setReplyTo(null); setNotice(tr("Bình luận đã được đăng.")); await load()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể đăng bình luận."))
    } finally { setBusy(false) }
  }

  async function saveComment(commentId: string) {
    if (!editingBody.trim() || busy) return
    setBusy(true); setError("")
    try {
      await courseFeedbackApi.updateComment(commentId, editingBody.trim())
      setEditingComment(null); setEditingBody(""); setNotice(tr("Bình luận đã được cập nhật.")); await load()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể cập nhật bình luận."))
    } finally { setBusy(false) }
  }

  async function deleteComment(comment: CourseComment) {
    if (busy || !window.confirm(tr("Xóa bình luận này?"))) return
    setBusy(true); setError("")
    try {
      await courseFeedbackApi.deleteComment(comment.id); setNotice(tr("Bình luận đã được xóa.")); await load()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể xóa bình luận."))
    } finally { setBusy(false) }
  }

  async function submitReport(event: FormEvent) {
    event.preventDefault()
    if (!user || !reportTarget || busy) return
    setBusy(true); setError("")
    try {
      await courseFeedbackApi.report(courseId, reportTarget.type, reportTarget.id, reportReason, reportDetails.trim())
      setReportTarget(null); setReportDetails(""); setNotice(tr("Báo cáo đã được gửi cho quản trị viên."))
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : tr("Không thể gửi báo cáo."))
    } finally { setBusy(false) }
  }

  const comments = data?.comments ?? []
  const roots = comments.filter((comment) => !comment.parent_comment_id)
  const replies = comments.filter((comment) => comment.parent_comment_id)
  const average = data?.summary.average_rating == null ? "—" : Number(data.summary.average_rating).toFixed(1)

  return <section className="course-feedback" aria-label={tr("Course feedback and discussion")}>
    <header className="course-feedback__summary">
      <div><p className="course-feedback__eyebrow">{tr("LEARNER FEEDBACK")}</p><h2>{tr("Reviews and course discussion")}</h2><p>{tr("Read reviews publicly. Learners enrolled in this course can rate, comment, reply, edit, and report content.")}</p></div>
      <div className="course-feedback__rating"><Star size={19} fill="currentColor"/><strong>{average}</strong><small>{tr("{count} ratings", { count: data?.summary.review_count ?? 0 })}</small></div>
    </header>
    {loading && <p role="status">{tr("Loading reviews and comments…")}</p>}
    {error && <div className="course-feedback__alert" role="alert"><span>{error}</span><Button variant="outline" onClick={() => void load()}>{tr("Try again")}</Button></div>}
    {notice && <p className="course-feedback__notice" role="status">{notice}</p>}

    {user && data?.canParticipate && <section className="course-feedback__write">
      <div className="course-feedback__form-heading"><div><strong>{data.myReview && !editingReview ? tr("Your review") : data.myReview ? tr("Edit your review") : tr("Rate this course")}</strong><small>{tr("One review per course. You can update or remove it later.")}</small></div>
        {data.myReview && !editingReview && <Button variant="outline" onClick={() => setEditingReview(true)}><Pencil size={14}/>{tr("Edit")}</Button>}
      </div>
      {(!data.myReview || editingReview) && <form onSubmit={(event) => void saveReview(event)}>
        <div className="course-feedback__stars" role="radiogroup" aria-label={tr("Choose rating")}>
          {[1,2,3,4,5].map((value) => <button key={value} type="button" role="radio" aria-checked={reviewRating===value} aria-label={tr("{count} stars", { count:value })} onClick={() => setReviewRating(value)}><Star size={21} fill={value<=reviewRating?"currentColor":"none"}/></button>)}
          <span>{tr("{count} out of 5", { count: reviewRating })}</span>
        </div>
        <textarea value={reviewBody} onChange={(event) => setReviewBody(event.target.value)} maxLength={4000} rows={3} placeholder={tr("What helped you learn? Share a specific experience.")} />
        <div className="course-feedback__form-actions"><small>{reviewBody.length}/4000</small><Button type="submit" disabled={busy}>{tr(data.myReview ? "Save review" : "Publish review")}</Button>{data.myReview && <Button type="button" variant="outline" onClick={() => setEditingReview(false)}>{tr("Cancel")}</Button>}</div>
      </form>}
      {data.myReview && !editingReview && <div className="course-feedback__own-review"><div className="course-feedback__stars course-feedback__stars--static">{Array.from({length:5},(_,i)=><Star key={i} size={16} fill={i<data.myReview!.rating?"currentColor":"none"}/>)}</div><p>{data.myReview.body || tr("No written comment.")}</p><small>{tr("Updated {date}", { date: date(data.myReview.updated_at) })}</small><button type="button" onClick={() => void deleteReview()} disabled={busy} aria-label={tr("Delete review")}><Trash2 size={15}/></button></div>}
    </section>}
    {user && !data?.canParticipate && <p className="course-feedback__eligibility">{tr("Enroll in this course to post a rating or join the discussion. Reviews remain visible to everyone.")}</p>}
    {!user && <p className="course-feedback__eligibility">{tr("Sign in and enroll in this course to leave a rating or join the discussion.")}</p>}

    <section className="course-feedback__reviews">
      <div className="course-feedback__section-heading"><h3>{tr("Learner reviews")}</h3>{user && <button type="button" onClick={() => setReportTarget({type:"COURSE"})}><Flag size={14}/>{tr("Report course")}</button>}</div>
      {!loading && (data?.reviews.length ?? 0) === 0 && <p className="course-feedback__empty">{tr("No reviews yet. The first enrolled learner can share a review.")}</p>}
      {data?.reviews.map((review) => <article className="course-feedback__review" key={review.id}>
        <div className="course-feedback__review-meta"><strong>{review.learner_name}</strong><span>{Array.from({length:review.rating},(_,i)=><Star key={i} size={13} fill="currentColor"/>)}</span><time>{date(review.created_at)}</time>
          {user?.id !== review.learner_id && user && <button type="button" aria-label={tr("Report review")} onClick={() => setReportTarget({type:"REVIEW",id:review.id})}><Flag size={14}/></button>}
        </div><p>{review.body || tr("Rating only")}</p>
      </article>)}
    </section>

    <section className="course-feedback__discussion">
      <div className="course-feedback__section-heading"><div><h3>{tr("Course discussion")}</h3><small>{tr("{count} comments", { count: data?.summary.comment_count ?? 0 })}</small></div></div>
      {data?.canParticipate && <form className="course-feedback__comment-form" onSubmit={(event) => void postComment(event)}>
        {replyTo && <p>{tr("Replying to {name}", {name:replyTo.author_name})}<button type="button" onClick={() => setReplyTo(null)}>{tr("Cancel")}</button></p>}
        <textarea rows={2} maxLength={4000} value={commentBody} onChange={(event) => setCommentBody(event.target.value)} placeholder={tr("Ask a question or share a learning tip...")} />
        <div><small>{commentBody.length}/4000</small><Button type="submit" disabled={busy || !commentBody.trim()}><MessageCircle size={14}/>{tr(replyTo ? "Reply" : "Post comment")}</Button></div>
      </form>}
      {!loading && comments.length === 0 && <p className="course-feedback__empty">{tr("No discussion yet.")}</p>}
      <div className="course-feedback__comments">{roots.map((root) => <div key={root.id}>
        {[root,...replies.filter((reply) => reply.parent_comment_id===root.id)].map((comment) => <article key={comment.id} className={`course-feedback__comment${comment.parent_comment_id?" is-reply":""}`}>
          <div className="course-feedback__comment-head"><strong>{comment.author_name}</strong><time>{date(comment.created_at)}</time>
            {user?.id === comment.author_user_id && editingComment!==comment.id && <><button type="button" aria-label={tr("Edit comment")} onClick={() => {setEditingComment(comment.id);setEditingBody(comment.body)}}><Pencil size={13}/></button><button type="button" aria-label={tr("Delete comment")} onClick={() => void deleteComment(comment)}><Trash2 size={13}/></button></>}
            {user && user.id!==comment.author_user_id && <button type="button" aria-label={tr("Report comment")} onClick={() => setReportTarget({type:"COMMENT",id:comment.id})}><Flag size={13}/></button>}
          </div>
          {editingComment===comment.id ? <div className="course-feedback__edit"><textarea value={editingBody} onChange={(event)=>setEditingBody(event.target.value)} maxLength={4000}/><Button disabled={busy} onClick={()=>void saveComment(comment.id)}>{tr("Save")}</Button><Button variant="outline" onClick={()=>setEditingComment(null)}>{tr("Cancel")}</Button></div> : <p>{comment.body}</p>}
          {data?.canParticipate && <button className="course-feedback__reply" type="button" onClick={() => {setReplyTo(comment);document.querySelector(".course-feedback__comment-form textarea")?.scrollIntoView({behavior:"smooth",block:"center"})}}><Reply size={13}/>{tr("Reply")}</button>}
        </article>)}
      </div>)}</div>
    </section>

    {reportTarget && <div className="course-feedback__dialog-backdrop" role="presentation" onMouseDown={(event)=>{if(event.target===event.currentTarget)setReportTarget(null)}}><form className="course-feedback__dialog" role="dialog" aria-modal="true" aria-labelledby="course-feedback-report-title" onSubmit={(event)=>void submitReport(event)}>
      <div><h3 id="course-feedback-report-title">{tr("Report content")}</h3><button type="button" onClick={()=>setReportTarget(null)} aria-label={tr("Close")}>×</button></div>
      <p>{tr("The report will be reviewed by an administrator. Include enough detail to explain the issue.")}</p>
      <label>{tr("Reason")}<select value={reportReason} onChange={(event)=>setReportReason(event.target.value)}>{["SPAM","HARASSMENT","MISINFORMATION","PRIVACY","COPYRIGHT","OTHER"].map((reason)=><option key={reason}>{reason}</option>)}</select></label>
      <label>{tr("Details")}<textarea rows={4} maxLength={2000} value={reportDetails} onChange={(event)=>setReportDetails(event.target.value)} /></label>
      <div><Button type="submit" disabled={busy}>{tr("Send report")}</Button><Button type="button" variant="outline" onClick={()=>setReportTarget(null)}>{tr("Cancel")}</Button></div>
    </form></div>}
  </section>
}
