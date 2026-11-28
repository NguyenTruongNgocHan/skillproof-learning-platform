import { apiClient } from "@/api/client/apiClient"
export type CourseAnalytics = {
  course_id: string; learners: number; active_learners: number; completed_learners: number;
  assessment_attempts: number; passed_assessments: number; assignment_submissions: number;
  credited_learning_seconds: number; paid_orders: number; gross_paid_minor: number;
}
export const analyticsApi = {
  dashboard: (courseId: string) => apiClient.get<CourseAnalytics>(`/courses/${encodeURIComponent(courseId)}/analytics`),
  adminOverview: () => apiClient.get<Record<string, unknown>>("/admin/analytics/overview"),
  adminActivity: () => apiClient.get<Record<string, unknown>>("/admin/analytics/learning-activity"),
  event: async (_event: { organizationId: string; versionId: string | null; visitorId: string; requestId: string; kind: string; source: string; campaign: string }): Promise<never> => { throw new Error("Analytics event ingestion is not exposed by the current backend.") },
}
