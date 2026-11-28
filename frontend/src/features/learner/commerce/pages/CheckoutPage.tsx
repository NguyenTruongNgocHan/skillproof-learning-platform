import { useCallback, useEffect, useRef, useState } from "react"
import { Link, useSearchParams } from "react-router-dom"
import { WorkspacePage, Field, Facts, Status } from "@/components/workspace/WorkspacePage"
import { useRemote, useAction } from "@/hooks/useRemote"
import { RemoteState, ActionNotice } from "@/components/ui/RemoteState"
import { paymentApi } from "../../../shared/payment/api/paymentApi"
import type { Checkout } from "../../../shared/payment/types/payment.types"
import Button from "@/components/ui/Button"
import { date, money, useT } from "@/locales/index"
export default function CheckoutPage() {
  const t = useT()
  const [params] = useSearchParams()
  const type = params.get("type") ?? "COURSE",
    product = params.get("productId") ?? ""
  const [code, setCode] = useState("")
  const [checkout, setCheckout] = useState<Checkout | null>(null)
  const key = useRef(crypto.randomUUID())
  const orders = useRemote(useCallback(() => paymentApi.mine(), []))
  const reloadOrders = orders.reload
  const checkoutOrderId = checkout?.orderId
  const checkoutProvider = checkout?.provider
  const checkoutStatus = checkout?.status
  const action = useAction(orders.reload)
  const valid = Boolean(product && ["COURSE", "CERTIFICATE", "COMMUNITY"].includes(type))
  const relevant =
    orders.data?.filter((o) => o.productType === type && o.productId === product) ?? []
  const paid = relevant.find((o) => o.status === "PAID")
  const pendingOrder = relevant.find(
    (o) => o.status === "PENDING" && new Date(o.expiresAt).getTime() > Date.now(),
  )
  useEffect(() => {
    if (!checkoutOrderId || checkoutStatus !== "PENDING") return
    const timer = setInterval(() => {
      if (document.hidden) return
      const refresh =
        checkoutProvider === "ZALOPAY"
          ? paymentApi.reconcile(checkoutOrderId)
          : paymentApi.detail(checkoutOrderId)
      void refresh
        .then((order) => {
          reloadOrders()
          if (order.status !== "PENDING")
            setCheckout((p) => (p ? { ...p, status: order.status, checkoutUrl: null } : null))
        })
        .catch(() => {})
    }, 7000)
    return () => clearInterval(timer)
  }, [checkoutOrderId, checkoutProvider, checkoutStatus, reloadOrders])
  return (
    <WorkspacePage title={t("Checkout")}>
      <ActionNotice {...action} />
      <RemoteState {...orders} retry={orders.reload} />
      <section className="sporg-card">
        <Facts
          items={[
            [t("Product"), params.get("title") ?? t(type)],
            [
              t("Status"),
              <Status value={paid?.status ?? checkout?.status ?? "AWAITING_PAYMENT"} />,
            ],
          ]}
        />
        {!paid && !checkout && (
          <>
            {!pendingOrder && (
              <Field label={t("Voucher code (optional)")}>
                <input maxLength={40} value={code} onChange={(e) => { setCode(e.target.value); key.current = crypto.randomUUID() }} />
              </Field>
            )}
            <Button
              disabled={!valid || action.busy}
              onClick={() =>
                void action.run(async () => {
                  const pending = relevant.find(
                    (o) => o.status === "PENDING" && new Date(o.expiresAt).getTime() > Date.now(),
                  )
                  const result = await paymentApi.checkout(
                    type,
                    product,
                    pending?.idempotencyKey ?? key.current,
                    pending ? undefined : code.trim() || undefined,
                  )
                  const order = await paymentApi.detail(result.orderId)
                  setCheckout({ ...result, provider: order.provider })
                }, t("Order prepared"))
              }
            >
              {t(pendingOrder ? "Resume payment" : "Confirm order")}
            </Button>
          </>
        )}
        {checkout && (
          <>
            <Facts
              items={[
                [t("Total"), money(checkout.amountVnd)],
                [t("Expires"), date(checkout.expiresAt)],
              ]}
            />
            {checkout.checkoutUrl && checkout.status === "PENDING" && (
              <Button
                onClick={() => {
                  const url = new URL(checkout.checkoutUrl!)
                  const provider = checkout.provider ?? "VNPAY"
                  const allowedHost =
                    provider === "ZALOPAY"
                      ? /(^|\.)zalopay\.vn$/i.test(url.hostname)
                      : /(^|\.)vnpayment\.vn$/i.test(url.hostname)
                  if (url.protocol === "https:" && allowedHost) window.location.assign(url.href)
                }}
              >
                {t(checkout.provider === "ZALOPAY" ? "Pay with ZaloPay Sandbox" : "Pay with VNPay")}
              </Button>
            )}
            {checkout.status === "PENDING" && (
              <p>
                {t(
                  "Payment is pending provider confirmation. Returning to this page does not mark the order as paid.",
                )}
              </p>
            )}
            {["EXPIRED", "FAILED", "CANCELLED"].includes(checkout.status) && (
              <Button
                variant="outline"
                onClick={() => {
                  key.current = crypto.randomUUID()
                  setCheckout(null)
                }}
              >
                {t("New order")}
              </Button>
            )}
          </>
        )}
        {(paid || checkout?.status === "PAID") && (
          <div className="sporg-success" role="status">
            {t("Access granted")}
          </div>
        )}
      </section>
      <section className="sporg-card">
        <h2>{t("Orders")}</h2>
        {relevant.map((o) => (
          <div className="sporg-row" key={o.id}>
            <span>{date(o.createdAt)}</span>
            <strong>{money(o.amountVnd)}</strong>
            <Status value={o.status} />
          </div>
        ))}
        <Link to="/app/orders">{t("All orders")}</Link>
      </section>
    </WorkspacePage>
  )
}
