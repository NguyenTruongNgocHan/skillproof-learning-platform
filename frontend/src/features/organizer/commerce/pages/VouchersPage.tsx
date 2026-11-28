import { useCallback, useState } from "react"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { WorkspacePage, Field } from "@/components/workspace/WorkspacePage"
import { useAction, useRemote } from "@/hooks/useRemote"
import { RemoteState } from "@/components/ui/RemoteState"
import { ActionNotice } from "@/components/ui/RemoteState"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import { voucherApi } from "../../../shared/payment/api/voucherApi"

export default function VouchersPage() {
  useUiLocale()
  const [code, setCode] = useState("")
  const [discountType, setDiscountType] = useState<"FIXED" | "PERCENT">("PERCENT")
  const [discountValue, setDiscountValue] = useState(10)
  const [maxRedemptions, setMaxRedemptions] = useState(100)
  const [startsAt, setStartsAt] = useState("")
  const [endsAt, setEndsAt] = useState("")
  const vouchers = useRemote(useCallback(() => voucherApi.list(), []))
  const action = useAction(vouchers.reload)
  return <WorkspacePage title={tr("Voucher administration")}>
    <section className="sporg-card"><p>{tr("Create vouchers, inspect redemption counts and activate or deactivate codes. Discounts are applied atomically when the learner creates checkout.")}</p>
      <RemoteState {...vouchers} retry={vouchers.reload} />
      <div className="sporg-form">{vouchers.data?.map((voucher) => <article className="sporg-card" key={voucher.id}>
        <div className="sporg-row sporg-row--between"><strong>{voucher.code}</strong><span>{voucher.active ? tr("Active") : tr("Inactive")}</span></div>
        <p>{voucher.discount_type === "PERCENT" ? `${voucher.discount_value}%` : `${voucher.discount_value.toLocaleString()} ₫`} · {tr("Redemptions")}: {voucher.redemption_count}/{voucher.max_redemptions ?? tr("Unlimited")}</p>
        <p>{voucher.starts_at ? new Date(voucher.starts_at).toLocaleString() : tr("No start date")} – {voucher.ends_at ? new Date(voucher.ends_at).toLocaleString() : tr("No end date")}</p>
        <Button variant="outline" disabled={action.busy} onClick={() => void action.run(() => voucherApi.active(voucher.id, !voucher.active), tr("Voucher status updated."))}>{voucher.active ? tr("Deactivate") : tr("Activate")}</Button>
      </article>)}</div>
      <form className="sporg-form" onSubmit={(event) => { event.preventDefault(); void action.run(() => voucherApi.create({ code: code.trim().toUpperCase(), discountType, discountValue, maxRedemptions, startsAt: startsAt ? new Date(startsAt).toISOString() : null, endsAt: endsAt ? new Date(endsAt).toISOString() : null }), tr("Voucher created.")) }}>
        <Input label={tr("Code")} required maxLength={64} value={code} onChange={(event) => setCode(event.target.value)} />
        <Field label={tr("Discount type")}><select value={discountType} onChange={(event) => setDiscountType(event.target.value as "FIXED" | "PERCENT")}><option value="PERCENT">{tr("Percent")}</option><option value="FIXED">{tr("Fixed amount")}</option></select></Field>
        <Input label={tr(discountType === "PERCENT" ? "Discount percent" : "Discount amount") } type="number" required min={1} max={discountType === "PERCENT" ? 100 : undefined} value={discountValue} onChange={(event) => setDiscountValue(Number(event.target.value))} />
        <Input label={tr("Maximum redemptions (-1 for unlimited)")} type="number" required min={-1} value={maxRedemptions} onChange={(event) => setMaxRedemptions(Number(event.target.value))} />
        <Input label={tr("Starts at (optional)")} type="datetime-local" value={startsAt} onChange={(event) => setStartsAt(event.target.value)} />
        <Input label={tr("Ends at (optional)")} type="datetime-local" min={startsAt} value={endsAt} onChange={(event) => setEndsAt(event.target.value)} />
        <ActionNotice {...action} /><Button type="submit" disabled={action.busy || !code.trim()}>{tr("Create voucher")}</Button>
      </form>
    </section>
  </WorkspacePage>
}
