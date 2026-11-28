import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import PublicFooter from "@/layouts/PublicFooter"
import PublicHeader from "@/layouts/PublicHeader"
import Button from "@/components/ui/Button"
import { Link } from "react-router-dom"
export default function NotFoundPage() {
  useUiLocale()

  return (
    <div className="public-page">
      <PublicHeader />
      <main className="public-message-page">
        <div className="public-message-card">
          <span className="eyebrow">{"404 · NO ROUTE HERE"}</span>
          <h1>{tr("We couldn't find this page.")}</h1>
          <p>
            {tr(
              "The address may have changed. You can return to the homepage or use the navigation above.",
            )}
          </p>
          <Button asChild variant="primary">
            <Link to="/">{tr("Return to home")}</Link>
          </Button>
        </div>
      </main>
      <PublicFooter />
    </div>
  )
}
