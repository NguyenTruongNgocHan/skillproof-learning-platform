import { apiClient } from "@/api/client/apiClient"

export type RecommendationItem = {
  position: number
  course_id: string | null
  course_version_id: string | null
  library_resource_id: string | null
  target_type: "COURSE" | "LIBRARY_RESOURCE"
  title: string
  summary: string | null
  score: number
  explanation: Record<string, unknown>
}

export type RecommendationResult = {
  runId: string
  learningPath: RecommendationItem[]
  practiceResources: RecommendationItem[]
  items: RecommendationItem[]
}

export const recommendationApi = {
  get: (query: string, limit = 10) =>
    apiClient.get<RecommendationResult>(
      `/discovery/recommendations?${new URLSearchParams({ query: query.trim(), limit: String(limit) })}`,
    ),
}
