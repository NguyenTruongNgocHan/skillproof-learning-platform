import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import Button from "./Button"
export default function Pagination({
  page,
  totalPages,
  totalElements,
  hasNext,
  totalKnown = true,
  busy,
  onChange,
}: {
  page: number
  totalPages: number
  totalElements: number
  hasNext?: boolean
  totalKnown?: boolean
  busy?: boolean
  onChange: (page: number) => void
}) {
  useUiLocale()

  return (
    <nav className="platform-pagination" aria-label={tr("Pagination")}>
      <span>{totalKnown ? <>{totalElements} {tr("records · Page")} {page + 1} {tr("of")} {Math.max(1, totalPages)}</> : <>{tr("Page")} {page + 1}</>}</span>
      <div>
        <Button variant="outline" disabled={busy || page === 0} onClick={() => onChange(page - 1)}>
          {tr("Previous page")}
        </Button>
        <Button
          variant="outline"
          disabled={busy || (hasNext == null ? page + 1 >= totalPages : !hasNext)}
          onClick={() => onChange(page + 1)}
        >
          {tr("Next page")}
        </Button>
      </div>
    </nav>
  )
}
