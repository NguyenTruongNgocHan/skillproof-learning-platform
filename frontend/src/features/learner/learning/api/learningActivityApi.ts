import { apiClient } from "@/api/client/apiClient"

export type LearningSessionStatus = "ACTIVE" | "PAUSED" | "COMPLETED"
export interface LearningSession {
  id: string
  enrollmentId: string
  courseVersionId: string
  lessonId: string | null
  resourceId: string | null
  targetType: "LESSON" | "RESOURCE" | "QUIZ" | "ASSIGNMENT" | "ASSESSMENT"
  targetId: string
  status: LearningSessionStatus
  startedAt: string
  endedAt: string | null
  activeSeconds: number
}
export interface LearningSessionRow extends Record<string, unknown> {
  id: string
  enrollment_id: string
  target_type: string
  target_id: string
  status: LearningSessionStatus
  started_at: string
  ended_at: string | null
  credited_seconds: number
}
const uuid = () => crypto.randomUUID()
const enc = encodeURIComponent
const normalize = (row: LearningSessionRow): LearningSession => ({
  id: row.id, enrollmentId: row.enrollment_id, courseVersionId: "",
  lessonId: row.target_type === "LESSON" ? row.target_id : null, resourceId: row.target_type === "RESOURCE" ? row.target_id : null,
  targetType: row.target_type as LearningSession["targetType"], targetId: row.target_id,
  status: row.status, startedAt: row.started_at, endedAt: row.ended_at,
  activeSeconds: Number(row.credited_seconds ?? 0),
})
export const learningActivityApi = {
  async start(enrollmentId: string, targetType: LearningSession["targetType"], targetId: string): Promise<LearningSession> {
    const result = await apiClient.post<{ sessionId: string }>("/learning-activity/sessions", { enrollmentId, targetType, targetId, clientEventId: uuid() })
    return { id: result.sessionId, enrollmentId, courseVersionId: "", lessonId: targetType === "LESSON" ? targetId : null, resourceId: targetType === "RESOURCE" ? targetId : null, targetType, targetId, status: "ACTIVE", startedAt: new Date().toISOString(), endedAt: null, activeSeconds: 0 }
  },
  async heartbeat(session: LearningSession): Promise<LearningSession> {
    const result = await apiClient.post<{ creditedSeconds: number }>(`/learning-activity/sessions/${enc(session.id)}/heartbeat`, { clientEventId: uuid() })
    return { ...session, activeSeconds: session.activeSeconds + Number(result.creditedSeconds ?? 0) }
  },
  async transition(session: LearningSession, action: "PAUSE" | "RESUME" | "COMPLETE"): Promise<LearningSession> {
    await apiClient.post(`/learning-activity/sessions/${enc(session.id)}/transition`, { clientEventId: uuid(), action })
    return { ...session, status: action === "PAUSE" ? "PAUSED" : action === "RESUME" ? "ACTIVE" : "COMPLETED", endedAt: action === "COMPLETE" ? new Date().toISOString() : null }
  },
  history: async () => (await apiClient.get<LearningSessionRow[]>("/me/learning-activity/sessions")).map(normalize),
}
