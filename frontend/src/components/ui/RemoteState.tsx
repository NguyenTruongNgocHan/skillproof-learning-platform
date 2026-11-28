import { t as tr, tx, useLocale as useUiLocale } from "@/locales/index"
import Button from "./Button"
export function RemoteState({
  loading,
  error,
  retry,
}: {
  loading?: boolean
  error?: string
  retry?: () => void
}) {
  useUiLocale()

  if (error)
    return (
      <div className="sporg-alert" role="alert">
        <p>{tx(error)}</p>
        {retry && (
          <Button variant="outline" onClick={retry}>
            {tr("Try again")}
          </Button>
        )}
      </div>
    )
  if (loading)
    return (
      <div className="sporg-card" role="status" aria-busy="true">
        <p>{tr("Loading…")}</p>
        <div className="sporg-skeleton" />
        <div className="sporg-skeleton sporg-skeleton-short" />
      </div>
    )
  return null
}
export function ActionNotice({ error, success }: { error: string; success: string }) {
  useUiLocale()

  return (
    <>
      {error && (
        <p className="sporg-alert" role="alert">
          {tx(error)}
        </p>
      )}
      {success && (
        <p className="sporg-success" role="status">
          {tx(success)}
        </p>
      )}
    </>
  )
}
