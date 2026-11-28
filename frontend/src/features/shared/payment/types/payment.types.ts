export interface PaymentOrder {
  id: string
  productType: string
  productId: string
  idempotencyKey: string
  amountVnd: number
  status: "PENDING" | "PAID" | "FAILED" | "CANCELLED" | "EXPIRED" | "REFUNDED"
  createdAt: string
  expiresAt: string
  provider?: "VNPAY" | "ZALOPAY"
  providerTransaction?: string | null
  settledAt?: string | null
  transactionId?: string | null
  transactionStatus?: string | null
  refundId?: string | null
  refundStatus?: string | null
  refundReviewStatus?: string | null
  refundSubmissionStatus?: string | null
  refundReason?: string | null
  refundRequestedAt?: string | null
  refundSettledAt?: string | null
}
export interface Checkout {
  orderId: string
  status: "PENDING" | "PAID" | "FAILED" | "CANCELLED" | "EXPIRED" | "REFUNDED"
  amountVnd: number
  expiresAt: string
  checkoutUrl: string | null
  provider?: "VNPAY" | "ZALOPAY"
}
