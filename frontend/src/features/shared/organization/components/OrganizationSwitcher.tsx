import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import "@/features/shared/organization/styles/organizer.css"
export default function OrganizationSwitcher() {
  useUiLocale()

  const { organizations, organization, select, loading, error, refresh } = useOrganizationContext()
  if (!organizations.length) {
    if (!loading && !error) return null
    return (
      <div className="sp-org-switcher">
        <select aria-label={tr("Working organization")} disabled value="">
          <option value="">
            {loading ? tr("Loading organization…") : tr("Organization unavailable")}
          </option>
        </select>
      </div>
    )
  }
  return (
    <div className="sp-org-switcher">
      <label>
        <span className="sr-only">{tr("Working organization")}</span>
        <select
          aria-label={tr("Working organization")}
          disabled={loading}
          value={organization?.id ?? ""}
          onChange={(e) => select(e.target.value)}
        >
          {organizations.map((o) => (
            <option key={o.id} value={o.id}>
              {o.displayName}
            </option>
          ))}
        </select>
      </label>
      <button
        type="button"
        disabled={loading}
        aria-label={tr("Refresh organization membership and permissions")}
        onClick={() => void refresh()}
      >
        ↻
      </button>
    </div>
  )
}
