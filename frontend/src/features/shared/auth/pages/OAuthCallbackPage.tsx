import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { safeDestination } from "@/features/shared/auth/utils/authDestination"
import { getNextRouteAfterLogin } from "@/features/shared/auth/utils/authFlow"
import LoadingSpinner from "@/components/feedback/LoadingSpinner"
import BrandLogo from "@/components/ui/BrandLogo"
import { useToast } from "@/contexts/toast"
import { useEffect } from "react"
import { useNavigate } from "react-router-dom"

export default function OAuthCallbackPage() {
  useUiLocale()

  const navigate = useNavigate()
  const { refreshSession } = useAuth()
  const { toast } = useToast()

  useEffect(() => {
    refreshSession()
      .then((user) => {
        if (!user) throw new Error(tr("OAuth session was not created."))
        toast("success", tr("Google sign-in completed successfully."))
        const destination = safeDestination(sessionStorage.getItem("skillproof.auth.returnTo"))
        if (user.emailVerificationStatus !== "UNVERIFIED")
          sessionStorage.removeItem("skillproof.auth.returnTo")
        navigate(
          user.emailVerificationStatus === "UNVERIFIED"
            ? getNextRouteAfterLogin(user)
            : (destination ?? getNextRouteAfterLogin(user)),
          { replace: true },
        )
      })
      .catch(() => navigate("/login?oauth=failed", { replace: true }))
  }, [navigate, refreshSession, toast])

  return (
    <main
      className="min-h-screen flex items-center justify-center"
      style={{ background: "var(--bg)" }}
    >
      <div className="oauth-callback-card">
        <BrandLogo />
        <div className="oauth-loader">
          <LoadingSpinner size={24} />
        </div>
        <h1>{tr("Securing your SkillProof session")}</h1>
        <p>
          {tr(
            "Google has confirmed your identity. We are preparing the correct workspace for your role.",
          )}
        </p>
      </div>
    </main>
  )
}
