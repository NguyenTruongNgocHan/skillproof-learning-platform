import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import LegalLayout from "@/features/shared/marketing/components/LegalLayout"
export default function TermsPage() {
  useUiLocale()

  return (
    <LegalLayout
      title={tr("Terms of use")}
      intro={tr("Rules for accessing SkillProof while the learning platform is in development.")}
    >
      <section>
        <h2>{tr("Accounts")}</h2>
        <p>
          {tr(
            "Use accurate account and organization information. Keep your sign-in credentials private. Account access may be disabled when required to protect the service or investigate misuse. An Organizer account alone does not authorize official publishing or certificate issuance.",
          )}
        </p>
      </section>
      <section>
        <h2>{tr("Organization review")}</h2>
        <p>
          {tr(
            "An organization application is reviewed by a platform administrator. Submission does not guarantee approval. A rejected applicant can read the reason, update the application and submit it again. Organization permissions depend on approval, active membership and specific authority grants.",
          )}
        </p>
      </section>
      <section>
        <h2>{tr("Content and credentials")}</h2>
        <p>
          {tr(
            "Published course content, learning progress and assessment attempts belong to the enrolled course version. Practice and mock scores do not represent an official result. Organizer content must be their own work or used with permission. Realtime challenges, payment processing and certificate proof are available according to their current platform status. Learning completion is not itself an issued or state-recognized certificate.",
          )}
        </p>
      </section>
      <section>
        <h2>{tr("Acceptable use")}</h2>
        <p>
          {tr(
            "Do not attempt to access another user's account or organization data, impersonate an organization, disrupt the platform or submit misleading review information. Organization members must only use capabilities granted to them.",
          )}
        </p>
      </section>
      <section>
        <h2>{tr("Availability and changes")}</h2>
        <p>
          {tr(
            "During development, features may change or be unavailable. Before public launch, the project owner must complete the operator identity, contact details, dispute process and any service-specific commercial terms, then review this draft.",
          )}
        </p>
      </section>
    </LegalLayout>
  )
}
