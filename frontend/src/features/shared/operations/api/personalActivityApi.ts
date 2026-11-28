import { learningActivityApi, type LearningSession } from "@/features/learner/learning/api/learningActivityApi"

export type PersonalActivityItem = LearningSession
export const personalActivityApi = { page: async (_page: number) => learningActivityApi.history() }
