import type { Account } from "@/features/admin/types/admin.types"
import { apiClient } from "@/api/client/apiClient"

export const adminApi = {
  changeRole: (accountId: string, role: Account["role"]) =>
    apiClient.patch(`/admin/accounts/${accountId}/role`, { role }),
  changeStatus: (accountId: string, status: Account["status"]) =>
    apiClient.patch(`/admin/accounts/${accountId}/status`, { status }),
}
