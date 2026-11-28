import { apiClient } from "@/api/client/apiClient"

const e = encodeURIComponent

export interface CourseReview {
  id: string
  learner_id: string
  learner_name: string
  rating: number
  body: string | null
  created_at: string
  updated_at: string
}

export interface CourseComment {
  id: string
  course_id: string
  author_user_id: string
  author_name: string
  parent_comment_id: string | null
  body: string
  created_at: string
  updated_at: string
}

export interface CourseFeedback {
  summary: { review_count: number; average_rating: number | null; comment_count: number }
  reviews: CourseReview[]
  comments: CourseComment[]
  myReview: CourseReview | null
  canParticipate: boolean
}

export const courseFeedbackApi = {
  get: (courseId: string) => apiClient.get<CourseFeedback>(`/courses/${e(courseId)}/feedback?limit=50&offset=0`),
  createReview: (courseId: string, rating: number, body: string) =>
    apiClient.post<{ reviewId: string }>(`/courses/${e(courseId)}/reviews`, { rating, body }),
  updateReview: (reviewId: string, rating: number, body: string) =>
    apiClient.put(`/me/course-reviews/${e(reviewId)}`, { rating, body }),
  deleteReview: (reviewId: string) => apiClient.delete(`/me/course-reviews/${e(reviewId)}`),
  createComment: (courseId: string, body: string, parentCommentId?: string) =>
    apiClient.post<{ commentId: string }>(`/courses/${e(courseId)}/comments`, { body, parentCommentId }),
  updateComment: (commentId: string, body: string) =>
    apiClient.put(`/me/course-comments/${e(commentId)}`, { body }),
  deleteComment: (commentId: string) => apiClient.delete(`/me/course-comments/${e(commentId)}`),
  report: (courseId: string, targetType: "COURSE" | "REVIEW" | "COMMENT", targetId: string | undefined, reasonCode: string, details: string) =>
    apiClient.post<{ reportId: string }>(`/courses/${e(courseId)}/feedback-reports`, {
      targetType,
      ...(targetType === "REVIEW" ? { reviewId: targetId } : {}),
      ...(targetType === "COMMENT" ? { commentId: targetId } : {}),
      reasonCode,
      details,
    }),
}
