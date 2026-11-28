import { apiClient } from "@/api/client/apiClient"
import type { PaymentOrder, Checkout } from "../types/payment.types"
const e = encodeURIComponent
type Row = Record<string, unknown>
function mapOrder(row: Row): PaymentOrder {
  const rawType = String(row.order_type ?? row.product_type ?? "COURSE")
  const productType = ({
    COURSE_ACCESS: "COURSE",
    CERTIFICATE_FEE: "CERTIFICATE",
    COMMUNITY_ACCESS: "COMMUNITY",
  } as Record<string, string>)[rawType] ?? rawType
  return {
    id: String(row.id ?? row.order_id ?? ""),
    productType,
    productId: String(row.course_version_id ?? row.community_content_id ?? row.product_id ?? ""),
    idempotencyKey: String(row.idempotency_key ?? ""),
    amountVnd: Number(row.amount_minor ?? row.amount_vnd ?? 0),
    status: String(row.order_status ?? row.status ?? "PENDING") as PaymentOrder["status"],
    createdAt: String(row.created_at ?? ""),
    expiresAt: String(row.expires_at ?? ""),
    provider: row.provider == null ? undefined : String(row.provider) as PaymentOrder["provider"],
    providerTransaction: row.provider_reference == null && row.provider_transaction_id == null
      ? null
      : String(row.provider_reference ?? row.provider_transaction_id),
    transactionId: row.transaction_id == null ? null : String(row.transaction_id),
    transactionStatus: row.transaction_status == null ? null : String(row.transaction_status),
    settledAt: row.settled_at == null ? null : String(row.settled_at),
    refundId: row.refund_id == null ? null : String(row.refund_id),
    refundStatus: row.refund_status == null ? null : String(row.refund_status),
    refundReviewStatus: row.refund_review_status == null ? null : String(row.refund_review_status),
    refundSubmissionStatus: row.refund_submission_status == null ? null : String(row.refund_submission_status),
    refundReason: row.refund_reason == null ? null : String(row.refund_reason),
    refundRequestedAt: row.refund_requested_at == null ? null : String(row.refund_requested_at),
    refundSettledAt: row.refund_settled_at == null ? null : String(row.refund_settled_at),
  }
}
export const paymentApi = {
  async search(status: string, page: number) {
    // The history endpoint is offset based and has no count endpoint. Fetch its
    // maximum supported window, then paginate the returned snapshot consistently.
    const rows = await apiClient.get<Row[]>("/me/payment-orders?limit=100&offset=0")
    const filtered = rows.map(mapOrder).filter((order) => !status || order.status === status)
    const size = 20
    return {
      content: filtered.slice(page * size, (page + 1) * size),
      totalElements: filtered.length,
      totalPages: Math.max(1, Math.ceil(filtered.length / size)),
      page,
      size,
    }
  },
  async detail(id: string) { return mapOrder(await apiClient.get<Row>(`/payment-orders/${e(id)}`)) },
  async mine() { return (await apiClient.get<Row[]>("/me/payment-orders?limit=100&offset=0")).map(mapOrder) },
  reconcile: async (id: string) => paymentApi.detail(id),
  async checkout(type: string, productId: string, key: string, voucherCode?: string): Promise<Checkout> {
    const body = { idempotencyKey: key, ...(voucherCode ? { voucherCode } : {}) }
    const path = type === "COURSE" ? `/course-versions/${e(productId)}/payment-orders` : type === "COMMUNITY" ? `/community/content/${e(productId)}/payment-orders` : type === "CERTIFICATE" ? `/course-versions/${e(productId)}/certificate-payment-orders` : null
    if (!path) throw new Error("This product type is not supported by the current checkout API.")
    const raw = await apiClient.post<Row>(path, body)
    return { orderId: String(raw.orderId), status: String(raw.status ?? "PENDING") as Checkout["status"], amountVnd: Number(raw.amountMinor ?? 0), expiresAt: String(raw.expiresAt ?? ""), checkoutUrl: raw.checkoutUrl == null ? null : String(raw.checkoutUrl), provider: raw.provider == null ? undefined : String(raw.provider) as Checkout["provider"] }
  },
  requestRefund: (transactionId: string, reason: string) => apiClient.post<Row>(`/me/payment-transactions/${e(transactionId)}/refunds`, { reason }),
  refunds: () => apiClient.get<Row[]>("/me/payment-refunds"),
}
