import { apiClient } from "@/api/client/apiClient"
import type { LibraryInput, LibraryResource } from "../types/library.types"
import type { MediaItem } from "@/features/shared/media/types/media.types"
const enc = encodeURIComponent
type Row = Record<string, unknown>
const normalize = (row: Row): LibraryResource => ({
  id: String(row.id ?? row.resource_id ?? ""), title: String(row.title ?? ""),
  summary: String(row.description ?? row.summary ?? ""), body: String(row.body ?? ""),
  priceVnd: Number(row.price_minor ?? 0), accessMode: row.visibility === "PRIVATE" ? "RESTRICTED" : "PUBLIC",
  organizationId: null, status: String(row.status ?? "DRAFT") as LibraryResource["status"],
  reviewReason: row.decision_reason == null ? null : String(row.decision_reason),
  createdAt: String(row.created_at ?? ""),
})
function payload(input: LibraryInput) {
  if (input.priceVnd > 0) throw new Error("Paid library resources are not supported by the current backend contract.")
  return { resourceType: "DOCUMENT", visibility: input.accessMode === "RESTRICTED" ? "PRIVATE" : "PUBLIC", title: input.title, description: input.summary, body: input.body }
}
export const libraryApi = {
  async reviewQueue(_page: number) { return (await apiClient.get<Row[]>("/admin/library/review-queue")).map(normalize) },
  reviewDetail: async (id: string) => {
    const row = (await apiClient.get<Row[]>("/admin/library/review-queue")).find((x) => String(x.id) === id)
    if (!row) throw new Error("Library resource is no longer in the review queue.")
    return normalize(row)
  },
  review: (id: string, approved: boolean, reason: string) => apiClient.post(`/admin/library/resources/${enc(id)}/decision`, { approved, reason }),
  async list(_org: string) { return (await apiClient.get<Row[]>("/library/resources?limit=100")).map(normalize) },
  async media(resourceId: string): Promise<MediaItem[]> {
    const rows = await apiClient.get<Row[]>(`/library/resources/${enc(resourceId)}/media`)
    return rows.map((row) => {
      const filename = String(row.original_filename ?? "file")
      const type = String(row.media_type ?? "application/octet-stream")
      return { id: String(row.media_asset_id ?? ""), name: filename, filename, mimeType: type, mediaType: type, size: 0, createdAt: "", position: Number(row.position ?? 0) }
    }).filter((item) => item.id)
  },
  async create(_org: string, input: LibraryInput) {
    const response = await apiClient.post<{ resourceId: string }>("/library/resources", payload(input))
    return { ...normalize({ ...input, id: response.resourceId, status: "DRAFT" }), organizationId: null }
  },
  async edit(id: string, input: LibraryInput): Promise<LibraryResource> {
    const row = await apiClient.put<Row>(`/library/resources/${enc(id)}`, payload(input))
    return normalize(row)
  },
  submit: (id: string) => apiClient.post(`/library/resources/${enc(id)}/submit-review`),
}
