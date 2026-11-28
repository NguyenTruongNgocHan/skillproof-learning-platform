import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { getNextRouteForUserState } from "@/features/shared/auth/utils/authFlow"
import Button from "@/components/ui/Button"
import Container from "@/components/ui/Container"
import { Link } from "react-router-dom"

export default function FinalCTASection() {
  useUiLocale()
  const { user } = useAuth()
  const accountTarget = user ? getNextRouteForUserState(user) : "/register"
  return (
    <section className="py-24" style={{ backgroundColor: "var(--bg-subtle)" }}>
      <Container>
        <div className="text-center">
          <h2 className="text-4xl md:text-5xl font-bold text-skin mb-5">
            {tr("Turn learning into proof.")}
          </h2>
          <p className="text-lg text-muted-skin max-w-xl mx-auto mb-10">
            {tr(
              "Browse course versions, learn and submit assessments, join realtime battles and verify issued certificates.",
            )}
          </p>

          <div className="flex flex-wrap justify-center gap-4 mb-6">
            <Button asChild variant="primary" size="lg">
              <Link to={accountTarget}>{user ? tr("My workspace") : tr("Create an account")}</Link>
            </Button>
            <Link
              to="/verify"
              className="px-6 py-3 text-base font-medium rounded-xl border border-skin text-skin bg-transparent hover:bg-brand-soft-skin transition-colors"
            >
              {tr("Verify a certificate")}
            </Link>
          </div>

          <a
            href="#organizations"
            className="text-sm text-muted-skin hover:text-brand-skin transition-colors"
          >
            {tr("For organizations →")}
          </a>
        </div>
      </Container>
    </section>
  )
}
