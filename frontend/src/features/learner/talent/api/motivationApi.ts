import { apiClient } from "@/api/client/apiClient"

/** The backend returns the persisted monthly leaderboard rows directly. */
export interface MotivationStanding {
  id: string
  display_name: string
  points: number
}

export const motivationApi = {
  leaderboard: (periodKey: string, limit = 50) =>
    apiClient.get<MotivationStanding[]>(
      `/leaderboards/${encodeURIComponent(periodKey)}?limit=${limit}`,
    ),
}
