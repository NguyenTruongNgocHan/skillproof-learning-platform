import { apiClient } from "@/api/client/apiClient"
export type ContributionStatus = "PENDING" | "APPROVED" | "REJECTED"
export type QuestionDifficulty = "VERY_EASY" | "EASY" | "MEDIUM" | "HARD" | "VERY_HARD"
export interface ContributionOption { body: string; correct: boolean }
export interface QuestionContribution {
  id: string; stem: string; proposed_stem?: string; proposed_explanation?: string
  options_json?: string | ContributionOption[]; proposed_options?: string | ContributionOption[]
  skill_id?: string; skill_ids?: string | string[]; difficulty: QuestionDifficulty
  visibility: "PRIVATE" | "PUBLIC"; status: ContributionStatus; created_at?: string; reason?: string | null
  duplicate_status?: string; duplicate_candidates?: DuplicateCandidate[]
}
export interface DuplicateWarning { code: string; candidateId: string; candidateStem: string; similarity: number }
export interface DuplicateCandidate {
  candidate_id: string
  existing_question_id: string
  existing_question_version_id: string
  similarity_score: number
  matching_tags: string | string[]
  matching_keywords: string | string[]
  difficulty_matches: boolean
  decision: "PENDING" | "DUPLICATE" | "NOT_DUPLICATE"
  existing_stem: string
  existing_difficulty: string
  review_reason?: string | null
}
export interface ContributionReviewDetail { contribution: QuestionContribution; warnings: DuplicateWarning[] }
const enc = encodeURIComponent
export const questionContributionApi = {
  async submit(input: { skillId: string; difficulty: QuestionDifficulty | number; stem: string; options: ContributionOption[]; explanation: string; visibility?: "PRIVATE" | "PUBLIC" }) {
    const difficulty = typeof input.difficulty === "number" ? (["VERY_EASY", "EASY", "MEDIUM", "HARD", "VERY_HARD"][Math.min(4, Math.max(0, input.difficulty - 1))] as QuestionDifficulty) : input.difficulty
    return apiClient.post<{ contributionId: string; status: string }>("/question-contributions", { sourceType: "DIRECT", visibility: input.visibility ?? "PRIVATE", skillIds: [input.skillId], difficulty, stem: input.stem, options: input.options.map((o) => ({ body: o.body, isCorrect: o.correct })), explanation: input.explanation })
  },
  async mine(_page = 0): Promise<QuestionContribution[]> { return apiClient.get<QuestionContribution[]>("/me/question-contributions") },
  queue: (_status?: ContributionStatus, _page = 0) => apiClient.get<QuestionContribution[]>("/admin/question-contributions"),
  async detail(id: string): Promise<ContributionReviewDetail> {
    const contribution = await apiClient.get<QuestionContribution & { duplicate_candidates?: DuplicateCandidate[] }>(`/question-contributions/${enc(id)}`)
    return { contribution, warnings: (contribution.duplicate_candidates ?? []).map((candidate) => ({
      code: candidate.decision, candidateId: candidate.candidate_id, candidateStem: candidate.existing_stem,
      similarity: Number(candidate.similarity_score),
    })) }
  },
  decideDuplicate: (candidateId: string, decision: "DUPLICATE" | "NOT_DUPLICATE", reason: string) =>
    apiClient.post(`/admin/question-duplicate-candidates/${enc(candidateId)}/decision`, { decision, reason }),
  decide: (id: string, input: { status: "APPROVED" | "REJECTED"; reason: string }) => apiClient.post(`/admin/question-contributions/${enc(id)}/decision`, { approved: input.status === "APPROVED", reason: input.reason }),
}
export function parseContributionOptions(value?: string | ContributionOption[]): ContributionOption[] {
  try {
    const parsed: unknown = Array.isArray(value) ? value : value ? JSON.parse(value) : []
    if (!Array.isArray(parsed)) return []
    return parsed.flatMap((raw) => {
      if (!raw || typeof raw !== "object") return []
      const option = raw as { body?: unknown; correct?: unknown; isCorrect?: unknown }
      if (typeof option.body !== "string") return []
      return [{ body: option.body, correct: option.correct === true || option.isCorrect === true }]
    })
  } catch { return [] }
}
