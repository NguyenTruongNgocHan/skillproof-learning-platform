import { apiClient } from "@/api/client/apiClient"

export type CommunityOption = { id: string; body: string; position: number }
export type CommunityQuestion = {
  question_version_id: string
  stem: string
  difficulty?: string
  position: number
  points?: number
  options: CommunityOption[]
}
export type CommunityDetail = {
  id: string
  title: string
  content_type?: string
  revision_id?: string
  revision_body?: string
  author_user_id?: string
  questions: CommunityQuestion[]
}

function parseJsonValue(value: unknown): unknown {
  if (Array.isArray(value)) return value
  if (typeof value === "string") {
    try { return JSON.parse(value) as unknown } catch { return [] }
  }
  if (value && typeof value === "object") {
    const record = value as Record<string, unknown>
    if ("value" in record) return parseJsonValue(record.value)
  }
  return []
}

export function normalizeCommunityDetail(raw: unknown): CommunityDetail {
  const root = raw && typeof raw === "object" ? raw as Record<string, unknown> : {}
  const rawQuestions = Array.isArray(root.questions) ? root.questions : []
  const questions = rawQuestions.map((item) => {
    const question = item && typeof item === "object" ? item as Record<string, unknown> : {}
    const rawOptions = parseJsonValue(question.options)
    const options = Array.isArray(rawOptions) ? rawOptions.map((item, index) => {
      const option = item && typeof item === "object" ? item as Record<string, unknown> : {}
      return {
        id: String(option.id ?? option.option_id ?? `${question.question_version_id ?? "question"}-${index}`),
        body: String(option.body ?? option.text ?? ""),
        position: Number(option.position ?? index + 1),
      }
    }).filter((option) => option.body.length > 0) : []
    return {
      question_version_id: String(question.question_version_id ?? question.id ?? ""),
      stem: String(question.stem ?? ""),
      difficulty: question.difficulty == null ? undefined : String(question.difficulty),
      position: Number(question.position ?? 0),
      points: question.points == null ? undefined : Number(question.points),
      options,
    }
  }).filter((question) => question.question_version_id && question.stem)
  return {
    id: String(root.id ?? ""),
    title: String(root.title ?? ""),
    content_type: root.content_type == null ? undefined : String(root.content_type),
    revision_id: root.revision_id == null ? undefined : String(root.revision_id),
    revision_body: root.revision_body == null ? undefined : String(root.revision_body),
    author_user_id: root.author_user_id == null ? undefined : String(root.author_user_id),
    questions,
  }
}

export const communityApi = {
  detail: async (contentId: string) => normalizeCommunityDetail(
    await apiClient.get<unknown>(`/community/content/${encodeURIComponent(contentId)}`),
  ),
}
