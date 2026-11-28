import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import PublicFooter from "@/layouts/PublicFooter"
import PublicHeader from "@/layouts/PublicHeader"
import type { ReactNode } from "react"
export default function LegalLayout({
  title,
  intro,
  children,
}: {
  title: string
  intro: string
  children: ReactNode
}) {
  useUiLocale()

  return (
    <div className="public-page">
      <PublicHeader />
      <main className="legal-page">
        <div className="legal-intro">
          <span className="eyebrow">{tr("SKILLPROOF · PRODUCT POLICY DRAFT")}</span>
          <h1>{tr(title)}</h1>
          <p>{intro}</p>
          <div className="legal-review-note" role="note">
            {tr(
              "Owner review required before public launch: confirm operator identity, contact channel, retention periods, infrastructure locations and all deployed integrations.",
            )}
          </div>
        </div>
        <article className="legal-content">{children}</article>
      </main>
      <PublicFooter />
    </div>
  )
}
