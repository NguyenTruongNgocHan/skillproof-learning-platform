import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { getNextRouteForUserState } from "@/features/shared/auth/utils/authFlow"
import Button from "@/components/ui/Button"
import Container from "@/components/ui/Container"
import { ArrowRight, CheckCircle2, Play, ShieldCheck, Sparkles } from "lucide-react"
import { Link } from "react-router-dom"

export default function HeroSection() {
  useUiLocale()
  const { user } = useAuth()
  return (
    <section className="marketing-hero">
      <div className="hero-glow hero-glow--one" />
      <div className="hero-glow hero-glow--two" />
      <Container>
        <div className="hero-layout">
          <div className="hero-copy">
            <div className="hero-kicker">
              <Sparkles size={14} />
              {tr("Build skills with a clear path")}
            </div>
            <h1>
              {tr("Build real skills.")}
              <br />
              <span>{tr("Make them undeniable.")}</span>
            </h1>
            <p>
              {tr(
                "SkillProof connects structured learning, meaningful assessment, and credentials designed for independent verification in one trusted journey.",
              )}
            </p>
            <div className="hero-actions">
              <Button asChild variant="primary" size="lg">
                <Link to={user ? getNextRouteForUserState(user) : "/register"}>
                  {user ? tr("My workspace") : tr("Create an account")} <ArrowRight size={17} />
                </Link>
              </Button>
              <a href="#how-it-works" className="hero-text-action">
                <span>
                  <Play size={14} fill="currentColor" />
                </span>
                {tr("See how it works")}
              </a>
            </div>
            <div className="hero-proof">
              {["Role-aware experience", tr("Secure identity flow"), tr("Credential roadmap")].map(
                (item) => (
                  <span key={item}>
                    <CheckCircle2 size={15} />
                    {item}
                  </span>
                ),
              )}
            </div>
          </div>
          <div className="hero-product" aria-label={tr("SkillProof learning progress preview")}>
            <div className="hero-product__top">
              <div>
                <span>{tr("LEARNING PATH PREVIEW")}</span>
                <h2>{tr("Backend Engineering")}</h2>
              </div>
              <div className="verified-pill">
                <ShieldCheck size={15} />
                {tr("Planned")}
              </div>
            </div>
            <div className="learning-ring">
              <div>
                <strong>{tr("Path")}</strong>
                <span>{tr("preview")}</span>
              </div>
            </div>
            <div className="hero-product__content">
              <div className="module-row module-row--done">
                <CheckCircle2 />
                <span>
                  <b>{tr("Programming foundations")}</b>
                  <small>{tr("Learning milestone")}</small>
                </span>
              </div>
              <div className="module-row module-row--done">
                <CheckCircle2 />
                <span>
                  <b>{tr("API design & REST")}</b>
                  <small>{tr("Practice milestone")}</small>
                </span>
              </div>
              <div className="module-row module-row--active">
                <span className="module-pulse" />
                <span>
                  <b>{tr("Cloud fundamentals")}</b>
                  <small>{tr("A structured next step")}</small>
                </span>
                <ArrowRight size={16} />
              </div>
            </div>
            <div className="floating-badge floating-badge--top">
              <Sparkles size={16} />
              <span>
                <b>{tr("Future guidance")}</b>
                <small>{tr("Planned recommendations")}</small>
              </span>
            </div>
            <div className="floating-badge floating-badge--bottom">
              <ShieldCheck size={16} />
              <span>
                <b>{tr("Certificate roadmap")}</b>
                <small>{tr("Planned for a future release")}</small>
              </span>
            </div>
          </div>
        </div>
      </Container>
    </section>
  )
}
