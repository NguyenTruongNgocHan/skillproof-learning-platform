import { apiClient } from "@/api/client/apiClient"

export type SalePolicyInput = {
  accessMode: "PUBLIC" | "RESTRICTED"
  learningPriceMinor: number
  certificatePriceMinor: number
  enrollmentOpenAt: string | null
  enrollmentCloseAt: string | null
}
const path = (version: string) => `/course-versions/${encodeURIComponent(version)}/sale-policy`
export const pricingApi = {
  get: (versionId: string) => apiClient.get<SalePolicyInput & { courseVersionId: string; active: boolean }>(path(versionId)),
  save: (versionId: string, input: SalePolicyInput) => apiClient.put(path(versionId), input),
}
