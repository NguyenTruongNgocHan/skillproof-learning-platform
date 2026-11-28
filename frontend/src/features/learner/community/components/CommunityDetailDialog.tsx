import { useCallback, useState } from "react"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import Button from "@/components/ui/Button"
import { Field } from "@/components/workspace/WorkspacePage"
import { useAction, useRemote } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { apiClient } from "@/api/client/apiClient"
import { communityApi } from "../api/communityApi"
import { useT } from "@/locales/index"

type Review = {
  id: string
  reviewer_name: string
  rating: number
  body: string | null
  created_at: string
}
type Comment = {
  id: string
  author_name: string
  body: string
  created_at: string
  parent_comment_id: string | null
}

export default function CommunityDetailDialog({
  contentId,
  close,
}: {
  contentId: string
  close: () => void
}) {
  const t = useT()
  const detail = useRemote(useCallback(() => communityApi.detail(contentId), [contentId]))
  const reviews = useRemote(
    useCallback(
      () =>
        apiClient.get<Review[]>(
          `/community/content/${encodeURIComponent(contentId)}/reviews?limit=30`,
        ),
      [contentId],
    ),
  )
  const comments = useRemote(
    useCallback(
      () =>
        apiClient.get<Comment[]>(
          `/community/content/${encodeURIComponent(contentId)}/comments?limit=30`,
        ),
      [contentId],
    ),
  )
  const action = useAction(async () => {
    await Promise.all([detail.reload(), reviews.reload(), comments.reload()])
  })
  const [rating, setRating] = useState(5)
  const [reviewBody, setReviewBody] = useState("")
  const [commentBody, setCommentBody] = useState("")
  return (
    <WorkspaceDialog
      title={detail.data?.title ?? t("Community practice")}
      busy={action.busy}
      close={close}
    >
      <RemoteState {...detail} retry={detail.reload} />
      {detail.data && (
        <>
          <p>{detail.data.content_type}</p>
          <p>{detail.data.revision_body}</p>
          {detail.data.questions.map((question) => (
            <article className="sporg-card" key={question.question_version_id}>
              <h3>
                {question.position}. {question.stem}
              </h3>
              <small>
                {question.difficulty ? t(question.difficulty) : "—"} · {question.points ?? 0}{" "}
                {t("points")}
              </small>
              <ul>
                {(Array.isArray(question.options) ? question.options : []).map((option) => (
                  <li key={option.id}>{option.body}</li>
                ))}
              </ul>
            </article>
          ))}
          <section className="sporg-card">
            <h3>{t("Reviews")}</h3>
            <RemoteState {...reviews} retry={reviews.reload} />
            {(reviews.data ?? []).map((review) => (
              <article key={review.id}>
                <strong>
                  {review.reviewer_name} · {review.rating}/5
                </strong>
                <p>{review.body}</p>
              </article>
            ))}
            <form
              className="sporg-form"
              onSubmit={(event) => {
                event.preventDefault()
                void action.run(async () => {
                  await apiClient.post(
                    `/community/content/${encodeURIComponent(contentId)}/reviews`,
                    { rating, body: reviewBody.trim() || null },
                  )
                  setReviewBody("")
                  await reviews.reload()
                }, t("Review saved."))
              }}
            >
              <Field label={t("Rating")}>
                <select value={rating} onChange={(event) => setRating(Number(event.target.value))}>
                  {[5, 4, 3, 2, 1].map((value) => (
                    <option key={value} value={value}>
                      {value}/5
                    </option>
                  ))}
                </select>
              </Field>
              <Field label={t("Your review")}>
                <textarea
                  maxLength={10000}
                  value={reviewBody}
                  onChange={(event) => setReviewBody(event.target.value)}
                />
              </Field>
              <Button disabled={action.busy} type="submit">
                {t("Save review")}
              </Button>
            </form>
          </section>
          <section className="sporg-card">
            <h3>{t("Comments")}</h3>
            <RemoteState {...comments} retry={comments.reload} />
            {(comments.data ?? []).map((comment) => (
              <article key={comment.id}>
                <strong>{comment.author_name}</strong>
                <p>{comment.body}</p>
              </article>
            ))}
            <form
              className="sporg-form"
              onSubmit={(event) => {
                event.preventDefault()
                void action.run(async () => {
                  await apiClient.post(
                    `/community/content/${encodeURIComponent(contentId)}/comments`,
                    { body: commentBody.trim() },
                  )
                  setCommentBody("")
                  await comments.reload()
                }, t("Comment posted."))
              }}
            >
              <Field label={t("Add a comment")}>
                <textarea
                  required
                  maxLength={10000}
                  value={commentBody}
                  onChange={(event) => setCommentBody(event.target.value)}
                />
              </Field>
              <Button disabled={action.busy || !commentBody.trim()} type="submit">
                {t("Post comment")}
              </Button>
            </form>
          </section>
          <ActionNotice {...action} />
        </>
      )}
    </WorkspaceDialog>
  )
}
