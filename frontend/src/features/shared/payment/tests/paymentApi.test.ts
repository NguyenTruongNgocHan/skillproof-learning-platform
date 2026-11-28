import { afterEach, describe, expect, it, vi } from "vitest"
import { paymentApi } from "../api/paymentApi"

const response = (body: unknown) =>
  new Response(JSON.stringify(body), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  })

describe("payment API contracts", () => {
  afterEach(() => vi.restoreAllMocks())

  it("normalizes certificate fee orders for checkout history", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(response([{
      id: "order-1",
      order_type: "CERTIFICATE_FEE",
      course_version_id: "version-1",
      amount_minor: 250000,
      order_status: "PENDING",
      idempotency_key: "key-1",
      created_at: "2026-11-23T00:00:00Z",
      expires_at: "2026-11-23T00:15:00Z",
    }]))

    const [order] = await paymentApi.mine()

    expect(order.productType).toBe("CERTIFICATE")
    expect(order.productId).toBe("version-1")
    expect(order.amountVnd).toBe(250000)
  })

  it("creates certificate fee orders through the version-scoped backend route", async () => {
    const fetcher = vi.spyOn(globalThis, "fetch").mockResolvedValue(response({
      orderId: "order-2",
      status: "PENDING",
      amountMinor: 250000,
      expiresAt: "2026-11-23T00:15:00Z",
      checkoutUrl: "https://sandbox.zalopay.vn/checkout",
      provider: "ZALOPAY",
    }))

    const order = await paymentApi.checkout("CERTIFICATE", "version/2", "key-2")

    expect(fetcher).toHaveBeenCalledWith(
      expect.stringContaining("/course-versions/version%2F2/certificate-payment-orders"),
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ idempotencyKey: "key-2" }),
      }),
    )
    expect(order.orderId).toBe("order-2")
    expect(order.provider).toBe("ZALOPAY")
  })
})
