import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useNavigate } from "react-router-dom"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useOrganizationContext } from "../providers/OrganizationProvider"
import Button from "@/components/ui/Button"

export function LegalReverificationPanel() {
  useUiLocale()
  const { user } = useAuth()
  const { organization } = useOrganizationContext()
  const navigate = useNavigate()

  if (!organization || organization.ownerUserId !== user?.id || organization.status !== "APPROVED")
    return null

  return (
    <section className="sporg-card">
      <h2>{tr("Update legal organization details")}</h2>
      <p>
        {tr(
          "The backend handles legal changes through a new organization profile revision and its normal evidence review. It does not expose a separate legal-reverification endpoint.",
        )}
      </p>
      <Button
        variant="outline"
        onClick={() => {
          if (
            window.confirm(
              tr(
                "Open the organization revision form? You can review the new details and evidence before submitting.",
              ),
            )
          )
            navigate("/onboarding/organizer")
        }}
      >
        {tr("Open organization revision")}
      </Button>
    </section>
  )
}
