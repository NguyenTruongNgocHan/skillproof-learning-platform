import { apiClient } from "@/api/client/apiClient"
import type { MediaItem, MediaScope } from "@/features/shared/media/types/media.types"
async function checksum(file: File) {
  const digest = await crypto.subtle.digest("SHA-256", await file.arrayBuffer())
  return [...new Uint8Array(digest)].map((x) => x.toString(16).padStart(2, "0")).join("")
}
async function signedUrlFetch(url: string, init: RequestInit) {
  const response = await fetch(url, { ...init, credentials: "omit" })
  if (!response.ok) throw new Error(`Media request failed (${response.status}).`)
  return response
}
export const mediaApi = {
  playback: async (id: string) => ({ ...(await apiClient.get<{ url: string; expiresInSeconds: number }>(`/media/assets/${encodeURIComponent(id)}/download-url`)), expiresAt: new Date(Date.now() + 600000).toISOString() }),
  list: async (_scope: MediaScope, _target?: string): Promise<MediaItem[]> => {
    const rows = await apiClient.get<Array<Record<string, unknown>>>("/media/assets")
    return rows.map((row) => ({
      id: String(row.id),
      name: String(row.original_filename ?? "media"),
      filename: String(row.original_filename ?? "media"),
      mimeType: String(row.content_type ?? "application/octet-stream"),
      mediaType: String(row.media_type ?? "OTHER"),
      size: Number(row.byte_size ?? 0),
      sha256: row.checksum_sha256 == null ? undefined : String(row.checksum_sha256),
      createdAt: String(row.created_at ?? ""),
    }))
  },
  upload: async (scope: MediaScope, target: string | undefined, file: File, evidenceType?: string): Promise<MediaItem> => {
    const item = await mediaApi.direct(scope, target, file)
    await mediaApi.finalizeUpload(scope, target, item, evidenceType)
    return item
  },
  finalizeUpload: async (scope: MediaScope, target: string | undefined, item: MediaItem, evidenceType?: string, position = 1): Promise<void> => {
    if (scope === "AVATAR") await mediaApi.setAvatar(item.id)
    if (scope === "COURSE_COVER" && target) await mediaApi.setCourseCover(target, item.id)
    if (scope === "ORGANIZATION" && target && evidenceType) await mediaApi.attachOrganizationEvidence(target, item.id, evidenceType)
    if ((scope === "RESOURCE" || scope === "LIBRARY") && target) await apiClient.post(`/library/resources/${encodeURIComponent(target)}/media`, { mediaAssetId: item.id, usageType: evidenceType || "ATTACHMENT", position })
  },
  direct: async (_scope: MediaScope, _target: string | undefined, file: File, onProgress?: (percent: number) => void): Promise<MediaItem> => {
    const sha256 = await checksum(file)
    const ticket = await apiClient.post<{ ticketId: string; uploadUrl: string; requiredHeaders: Record<string, string> }>("/media/upload-tickets", { filename: file.name, contentType: file.type || "application/octet-stream", byteSize: file.size, sha256 })
    onProgress?.(5)
    await signedUrlFetch(ticket.uploadUrl, { method: "PUT", headers: ticket.requiredHeaders, body: file })
    onProgress?.(90)
    const result = await apiClient.post<{ mediaAssetId: string }>(`/media/upload-tickets/${encodeURIComponent(ticket.ticketId)}/complete`, { filename: file.name, sha256 }, undefined, 600000)
    onProgress?.(100)
    return { id: result.mediaAssetId, name: file.name, filename: file.name, mimeType: file.type || "application/octet-stream", mediaType: file.type || "application/octet-stream", size: file.size, createdAt: new Date().toISOString() }
  },
  remove: async (id: string): Promise<void> => { await apiClient.delete(`/media/assets/${encodeURIComponent(id)}`) },
  download: async (item: MediaItem): Promise<Blob> => {
    const data = await apiClient.get<{ url: string }>(`/media/assets/${encodeURIComponent(item.id)}/download-url`)
    return (await signedUrlFetch(data.url, {})).blob()
  },
  save: async (item: MediaItem) => {
    const blob = await mediaApi.download(item)
    const url = URL.createObjectURL(blob)
    const a = document.createElement("a"); a.href = url; a.download = item.filename ?? item.name; document.body.append(a); a.click(); a.remove(); window.setTimeout(() => URL.revokeObjectURL(url), 60000)
  },
  setAvatar: (mediaAssetId: string) => apiClient.put("/media/me/avatar", { mediaAssetId }),
  attachOrganizationEvidence: (organizationId: string, mediaAssetId: string, evidenceType: string) => apiClient.post(`/media/organizations/${encodeURIComponent(organizationId)}/evidence`, { mediaAssetId, evidenceType }),
  setCourseCover: (versionId: string, mediaAssetId: string | null) => apiClient.put(`/media/course-versions/${encodeURIComponent(versionId)}/cover`, { mediaAssetId }),
  setOrganizationBrand: (organizationId: string, logoMediaAssetId: string | null, coverMediaAssetId: string | null) => apiClient.put(`/media/organizations/${encodeURIComponent(organizationId)}/brand`, { logoMediaAssetId, coverMediaAssetId }),
}
