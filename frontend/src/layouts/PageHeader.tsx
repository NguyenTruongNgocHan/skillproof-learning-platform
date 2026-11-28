import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import type { ReactNode } from "react"
import { Link } from "react-router-dom"
import { useAppShellPageTitle } from "@/layouts/AppShellContext"
export default function PageHeader({
  eyebrow,
  title,
  description,
  actions,
  breadcrumb,
}: {
  eyebrow?: string
  title: string
  description?: string
  actions?: ReactNode
  breadcrumb?: { label: string; to: string }
}) {
  useUiLocale()
  const shellTitle = useAppShellPageTitle()
  const titleAlreadyInShell = shellTitle === title

  return (
    <header
      className={`platform-page-header${titleAlreadyInShell ? " is-shell-title-present" : ""}`}
    >
      <div>
        {breadcrumb && (
          <nav aria-label={tr("Breadcrumb")}>
            <Link to={breadcrumb.to}>{breadcrumb.label}</Link> / <span>{title}</span>
          </nav>
        )}
        {eyebrow && <p className="platform-eyebrow">{eyebrow}</p>}
        {!titleAlreadyInShell && <h1>{title}</h1>}
        {description && <p className="platform-description">{description}</p>}
      </div>
      {actions && <div className="platform-page-actions">{actions}</div>}
    </header>
  )
}
