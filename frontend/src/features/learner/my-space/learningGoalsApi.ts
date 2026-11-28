import { apiClient } from "@/api/client/apiClient"

const e = encodeURIComponent

export type LearningGoal = {
  id: string
  skill_id: string | null
  skill_name: string | null
  skill_code: string | null
  title: string
  current_proficiency: number | null
  target_proficiency: number | null
  target_date: string | null
  weekly_goal_minutes: number | null
  is_primary: boolean
  status: "ACTIVE" | "PAUSED" | "COMPLETED"
  created_at: string
  updated_at: string
}

export type LearningGoalInput = {
  title: string
  skillId: string | null
  currentProficiency: number | null
  targetProficiency: number | null
  targetDate: string | null
  weeklyGoalMinutes: number | null
  isPrimary: boolean
  status: LearningGoal["status"]
}

export const learningGoalsApi = {
  list: () => apiClient.get<LearningGoal[]>("/me/learning-goals"),
  create: (input: LearningGoalInput) => apiClient.post<{ goalId: string }>("/me/learning-goals", input),
  update: (id: string, input: LearningGoalInput) => apiClient.put(`/me/learning-goals/${e(id)}`, input),
  archive: (id: string) => apiClient.delete<void>(`/me/learning-goals/${e(id)}`),
}
