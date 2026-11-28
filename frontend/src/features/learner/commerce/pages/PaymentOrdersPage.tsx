import { useCallback, useState } from "react"
import { Link, useSearchParams } from "react-router-dom"
import LearnerShell from "@/layouts/LearnerShell"
import { useRemote, useAction } from "@/hooks/useRemote"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import Pagination from "@/components/ui/Pagination"
import Button from "@/components/ui/Button"
import { paymentApi } from "../../../shared/payment/api/paymentApi"
import { Status } from "@/components/workspace/WorkspacePage"
import { date, t as tr, useLocale as useUiLocale } from "@/locales/index"
import "../../../shared/payment/styles/payment-orders.css"

type RefundRow = {
  id: string
  payment_transaction_id: string
  amount_minor: number
  status: string
  review_status: string
  review_reason: string | null
  submission_status: string
  reason: string
  requested_at: string
  reviewed_at: string | null
  settled_at: string | null
}

export default function PaymentOrdersPage() {
  useUiLocale()
  const [status, setStatus] = useState("")
  const [page, setPage] = useState(0)
  const [refundTarget, setRefundTarget] = useState<string | null>(null)
  const [refundReason, setRefundReason] = useState("")
  const [params] = useSearchParams()
  const returnedOrder = params.get("orderId") ?? params.get("apptransid") ?? ""
  const remote = useRemote(useCallback(() => paymentApi.search(status, page), [status, page]))
  const refunds = useRemote(useCallback(() => paymentApi.refunds() as Promise<RefundRow[]>, []))
  const action = useAction(async () => {
    await Promise.all([remote.reload(), refunds.reload()])
  })

  async function submitRefund(transactionId: string) {
    const reason = refundReason.trim()
    if (reason.length < 5 || reason.length > 100) return
    if (!window.confirm(tr("Submit a refund request for this payment? An administrator must review it."))) return
    await action.run(async () => {
      await paymentApi.requestRefund(transactionId, reason)
      setRefundTarget(null)
      setRefundReason("")
    }, tr("Refund request submitted"))
  }

  return (
    <LearnerShell>
      <section className="sporg payment-orders">
        <header className="sporg-heading">
          <p className="sporg-eyebrow">{tr("ACCOUNT AND BILLING")}</p>
          <h1>{tr("Payment orders")}</h1>
          <p>{tr("Review course and community payments, verify provider settlement, and follow refund decisions in one place.")}</p>
        </header>
        {returnedOrder && <ReturnedOrder id={returnedOrder} />}
        <ActionNotice {...action} />
        <section className="sporg-card payment-orders__history">
          <div className="payment-orders__toolbar">
            <div><h2>{tr("Order history")}</h2><p>{tr("The list shows up to the 100 most recent orders returned by the backend.")}</p></div>
            <label>{tr("Order status")}
              <select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }}>
                <option value="">{tr("All statuses")}</option>
                {["PENDING", "PAID", "FAILED", "CANCELLED", "EXPIRED"].map((value) => <option key={value}>{value}</option>)}
              </select>
            </label>
            <Button variant="outline" onClick={() => void Promise.all([remote.reload(), refunds.reload()])}>{tr("Refresh orders")}</Button>
          </div>
          <RemoteState {...remote} retry={remote.reload} />
          {remote.data?.content.length === 0 && <p className="payment-orders__empty">{tr("No orders match this filter.")}</p>}
          <div className="payment-orders__list">
            {remote.data?.content.map((order) => {
              const refundPending = order.refundId && order.refundStatus === "REQUESTED" && order.refundReviewStatus !== "REJECTED"
              const canRequest = order.provider === "ZALOPAY" && order.transactionStatus === "SUCCEEDED" && Boolean(order.transactionId) && !refundPending && order.refundStatus !== "SUCCEEDED"
              return <article key={order.id} className="payment-order-card">
                <div className="payment-order-card__heading"><div><span className="payment-order-card__type">{tr(order.productType)}</span><h3><Status value={order.status} /></h3></div><strong>{order.amountVnd.toLocaleString("vi-VN")} {tr("VND")}</strong></div>
                <dl>
                  <div><dt>{tr("Order ID")}</dt><dd><code>{order.id}</code></dd></div>
                  <div><dt>{tr("Created")}</dt><dd>{date(order.createdAt)}</dd></div>
                  <div><dt>{tr("Provider")}</dt><dd>{order.provider ?? "—"}</dd></div>
                  <div><dt>{tr("Payment transaction")}</dt><dd><code>{order.providerTransaction ?? "—"}</code></dd></div>
                  <div><dt>{tr("Provider status")}</dt><dd>{order.transactionStatus ?? "—"}{order.settledAt ? ` · ${tr("Settled")}: ${date(order.settledAt)}` : ""}</dd></div>
                </dl>
                {order.refundId && <div className="payment-order-card__refund" role="status">
                  <strong>{tr("Refund")}: {order.refundStatus} · {order.refundReviewStatus}</strong>
                  <span>{tr("Provider processing")}: {order.refundSubmissionStatus ?? "—"}</span>
                  {order.refundReason && <span>{tr("Reason")}: {order.refundReason}</span>}
                  {order.refundSettledAt && <span>{tr("Refund settled")}: {date(order.refundSettledAt)}</span>}
                </div>}
                {canRequest && <div className="payment-order-card__actions">
                  {refundTarget === order.transactionId ? <form onSubmit={(event) => { event.preventDefault(); if (order.transactionId) void submitRefund(order.transactionId) }}>
                    <label>{tr("Reason for refund")}
                      <textarea required minLength={5} maxLength={100} value={refundReason} onChange={(event) => setRefundReason(event.target.value)} placeholder={tr("Describe the issue with this payment.")} />
                      <small>{refundReason.trim().length}/100 · {tr("5 characters minimum")}</small>
                    </label>
                    <div><Button type="submit" disabled={action.busy || refundReason.trim().length < 5}>{tr("Submit request")}</Button><Button type="button" variant="outline" onClick={() => { setRefundTarget(null); setRefundReason("") }}>{tr("Cancel")}</Button></div>
                  </form> : <Button variant="outline" onClick={() => setRefundTarget(order.transactionId ?? null)}>{tr("Request a refund")}</Button>}
                </div>}
                {["PENDING", "EXPIRED", "FAILED", "CANCELLED"].includes(order.status) && <Link to={`/checkout?type=${encodeURIComponent(order.productType)}&productId=${encodeURIComponent(order.productId)}`}>{tr("Open checkout for this product")}</Link>}
              </article>
            })}
          </div>
          {remote.data && <Pagination {...remote.data} page={page} busy={remote.loading} onChange={setPage} />}
        </section>

        <section className="sporg-card payment-orders__refund-history">
          <div><h2>{tr("Refund request history")}</h2><p>{tr("A full refund removes course access only after the provider confirms settlement. A partial refund keeps access.")}</p></div>
          <RemoteState {...refunds} retry={refunds.reload} />
          {refunds.data?.length === 0 && <p>{tr("You have no refund requests.")}</p>}
          {(refunds.data ?? []).map((refund) => <article key={refund.id} className="payment-refund-row">
            <div><strong>{tr("Request")}: <code>{refund.id}</code></strong><small>{tr("Submitted")}: {date(refund.requested_at)} · {tr("Payment transaction")}: <code>{refund.payment_transaction_id}</code></small><p>{refund.reason}</p>{refund.review_reason && <p>{tr("Administrator decision")}: {refund.review_reason}</p>}</div>
            <div className="payment-refund-row__state"><Status value={refund.review_status} /><span>{tr("Provider")}: {refund.submission_status}</span><strong>{refund.amount_minor > 0 ? `${refund.amount_minor.toLocaleString("vi-VN")} ${tr("VND")}` : tr("Awaiting admin amount decision")}</strong></div>
          </article>)}
        </section>
        <Link to="/catalog">{tr("Return to course catalog")}</Link>
      </section>
    </LearnerShell>
  )
}

function ReturnedOrder({ id }: { id: string }) {
  useUiLocale()
  const remote = useRemote(useCallback(() => paymentApi.detail(id), [id]))
  const reconcile = useAction(remote.reload)
  return <section className="sporg-card payment-orders__returned">
    <h2>{tr("Returned payment")}</h2>
    <p>{tr("A browser redirect does not confirm payment. The server waits for a signed ZaloPay notification.")}</p>
    <RemoteState {...remote} retry={remote.reload} />
    {remote.data && <p role="status">{remote.data.status} · {remote.data.amountVnd.toLocaleString("vi-VN")} {tr("VND")}</p>}
    {remote.data?.provider === "ZALOPAY" && ["PENDING", "EXPIRED"].includes(remote.data.status) && <Button disabled={reconcile.busy} onClick={() => void reconcile.run(() => paymentApi.reconcile(id), tr("Payment status reconciled."))}>{tr("Reconcile ZaloPay status")}</Button>}
    <ActionNotice {...reconcile} />
    <Button variant="outline" onClick={remote.reload}>{tr("Check returned order")}</Button>
  </section>
}
