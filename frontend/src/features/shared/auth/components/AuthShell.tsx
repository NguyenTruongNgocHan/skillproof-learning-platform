import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import BrandLogo from "@/components/ui/BrandLogo"
import ThemeSwitcher from "@/components/ui/ThemeSwitcher"
import { ArrowLeft, CheckCircle2, ShieldCheck, Sparkles } from "lucide-react"
import type { ReactNode } from "react"
import { Link } from "react-router-dom"

interface AuthShellProps {
  children: ReactNode
  mode: "login" | "register"
  backAction?: () => void
  backTo?: string
  backLabel?: string
}

export default function AuthShell({
  children,
  mode,
  backTo = "/",
  backLabel = "Back to home",
  backAction,
}: AuthShellProps) {
  useUiLocale()

  const isLogin = mode === "login"

  return (
    <div className="auth-layout">
      <aside className="auth-story" aria-label={tr("About SkillProof")}>
        <BrandLogo />

        <div className="auth-story__body">
          <span className="auth-story__eyebrow">
            <Sparkles size={14} aria-hidden="true" />
            {isLogin ? tr("WELCOME BACK") : tr("YOUR PROOF STARTS HERE")}
          </span>

          <h2>
            {isLogin ? (
              <>
                {tr("Keep building.")}
                <br />
                {tr("Keep")}
                <span>{tr("proving.")}</span>
              </>
            ) : (
              <>
                {tr("Build skills.")}
                <br />
                {tr("Make them")}
                <span>{tr("count.")}</span>
              </>
            )}
          </h2>

          <p>
            {isLogin
              ? tr("Your learning, progress and achievements are waiting where you left them.")
              : tr(
                  "Learn with purpose, show what you can do, and carry trusted proof of your progress forward.",
                )}
          </p>

          <div className="auth-story__points">
            <span>
              <CheckCircle2 size={18} aria-hidden="true" />
              {tr("Structured learning with measurable progress")}
            </span>

            <span>
              <ShieldCheck size={18} aria-hidden="true" />
              {tr("Evidence you can confidently share")}
            </span>

            <span>
              <Sparkles size={18} aria-hidden="true" />
              {tr("One place to learn, practice and grow")}
            </span>
          </div>
        </div>

        <small>{tr("© 2026 SkillProof · Build skills. Prove them.")}</small>
      </aside>

      <main className="auth-main">
        <div className="auth-main__inner">
          <div className="auth-main__mobile-logo">
            <BrandLogo />
          </div>

          <div className="auth-main__nav">
            {backAction ? (
              <button type="button" className="auth-back" onClick={backAction}>
                <ArrowLeft size={16} aria-hidden="true" />
                {backLabel}
              </button>
            ) : (
              <Link to={backTo} className="auth-back">
                <ArrowLeft size={16} aria-hidden="true" />
                {backLabel}
              </Link>
            )}

            <ThemeSwitcher compact />
          </div>

          {children}
        </div>
      </main>
    </div>
  )
}
