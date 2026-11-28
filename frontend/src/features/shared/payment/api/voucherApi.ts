import { apiClient } from "@/api/client/apiClient"
export interface Voucher { id: string; code: string; discount_type: "FIXED" | "PERCENT"; discount_value: number; max_redemptions: number | null; starts_at: string | null; ends_at: string | null; active: boolean; redemption_count: number }
export interface VoucherInput { code: string; discountType: "FIXED" | "PERCENT"; discountValue: number; maxRedemptions: number; startsAt: string | null; endsAt: string | null }
export const voucherApi = {
  list: async (_type?: string, _product?: string): Promise<Voucher[]> => apiClient.get<Voucher[]>("/admin/vouchers"),
  create: (input: VoucherInput) => apiClient.post<{ voucherId: string }>("/admin/vouchers", input),
  active: (id: string, active: boolean) => apiClient.put(`/admin/vouchers/${encodeURIComponent(id)}/active`, { active }),
  quote: async (_productType: string, _productId: string, _code: string): Promise<never> => { throw new Error("Voucher quote API is not exposed. Submit the voucher code with the payment order.") },
}
