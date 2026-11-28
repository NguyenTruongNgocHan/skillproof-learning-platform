import { apiClient } from "@/api/client/apiClient"
import type { Notice, Audit, Page } from "../types/operations.types"
type Row = Record<string, unknown>
const noticeLink = (subjectType: string, subjectId: string) => {
  switch (subjectType.toUpperCase()) {
    case "COURSE": return `/catalog/${encodeURIComponent(subjectId)}`
    case "COMMUNITY_CONTENT": return `/app/community?content=${encodeURIComponent(subjectId)}`
    case "CERTIFICATE": return `/app/certificates/${encodeURIComponent(subjectId)}`
    default: return "/app/notifications"
  }
}
export const operationsApi = {
  async notices(page = 0): Promise<Page<Notice>> {
    const size = 20
    const result = await apiClient.get<Row>(`/notifications?limit=${size}&offset=${page * size}`)
    const rows = Array.isArray(result.content) ? result.content as Row[] : []
    const content = rows.map((row) => {
      let payload: Row = {}
      if (typeof row.payload === "string") {
        try { payload = JSON.parse(row.payload) as Row } catch { payload = {} }
      } else if (typeof row.payload === "object" && row.payload) payload = row.payload as Row
      const subjectType = String(row.subject_type ?? "")
      const subjectId = String(row.subject_id ?? "")
      return {
        id: String(row.id), category: String(row.notification_type ?? "GENERAL"),
        message: String(payload.message ?? payload.title ?? row.notification_type ?? "Notification"),
        link: String(payload.link ?? noticeLink(subjectType, subjectId)),
        createdAt: String(row.created_at ?? ""), readAt: row.read_at ? String(row.read_at) : null,
      }
    })
    const totalElements = Number(result.totalElements ?? content.length)
    return {
      content,
      totalElements,
      totalPages: Math.max(1, Math.ceil(totalElements / size)),
      unreadCount: Number(result.unreadCount ?? 0),
    }
  },
  read: (id: string) => apiClient.post(`/notifications/${encodeURIComponent(id)}/read`),
  audit: async (_organizationId: string, _page = 0): Promise<Page<Audit>> => { throw new Error("Organization audit history is not exposed by the current backend. Security audit search is admin-only.") },
}
