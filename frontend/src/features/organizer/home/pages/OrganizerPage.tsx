import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { Link } from "react-router-dom"
import { BookOpen, Users, ArrowUpRight, FileCheck2 } from "lucide-react"
import { OrganizerSurface } from "../../../shared/organization/components/OrganizerSurface"
import { OrganizationIdentity } from "../../../shared/organization/components/OrganizationIdentity"
import { OrganizerDashboardFrame } from "../../../shared/organization/components/OrganizerDashboardFrame"
import { useOrganizationContext } from "../../../shared/organization/providers/OrganizationProvider"
import Button from "@/components/ui/Button"
export default function OrganizerPage() {
  useUiLocale()

  const { organization, grants, owned, select } = useOrganizationContext()
  const links = [
    {
      label: tr("Organization & team"),
      text: "Manage your profile and collaborators.",
      to: "/organizer/organization",
      icon: Users,
    },
    ...(grants.includes("MANAGE_CONTENT")
      ? [
          {
            label: tr("Courses"),
            text: "Continue authoring or start a new course.",
            to: "/organizer/courses",
            icon: BookOpen,
          },
        ]
      : []),
    ...(grants.includes("ISSUE_CERTIFICATES")
      ? [
          {
            label: tr("Certifications"),
            text: "Review eligibility and issue certificates.",
            to: "/organizer/certifications",
            icon: FileCheck2,
          },
        ]
      : []),
  ]
  return (
    <OrganizerSurface
      title={tr("Overview")}
      description={tr("Your organization, your team, your next steps.")}
    >
      {organization && <OrganizationIdentity organization={organization} />}
      <section className="sporg-quick-actions" aria-label={tr("Workspace shortcuts")}>
        {links.map(({ label, text, to, icon: Icon }) => (
          <Link key={to} to={to}>
            <Icon size={21} />
            <div>
              <strong>{label}</strong>
              <small>{text}</small>
            </div>
            <ArrowUpRight size={16} />
          </Link>
        ))}
      </section>
      <div className="sporg-grid">
        <section className="sporg-card">
          <h2>{tr("Your responsibilities")}</h2>
          <div className="sporg-grant-chips">
            {grants.length ? (
              grants.map((g) => (
                <span className="sporg-tag" key={g}>
                  {
                    {
                      VIEW_ANALYTICS: tr("View analytics"),
                      MANAGE_PRICING: tr("Manage pricing"),
                      MANAGE_FEEDBACK: tr("Manage feedback"),
                      GRADE_ASSIGNMENTS: tr("Grade assignments"),
                      MANAGE_PROFILE: tr("Profile management"),
                      MANAGE_MEMBERS: tr("Team management"),
                      MANAGE_CONTENT: tr("Content authoring"),
                      ISSUE_CERTIFICATES: tr("Certificate issuance"),
                    }[g]
                  }
                </span>
              ))
            ) : (
              <p>
                {tr(
                  "You have read access. Ask your organization manager to assign responsibilities.",
                )}
              </p>
            )}
          </div>
        </section>
        <section className="sporg-card">
          <h2>{tr("Your application")}</h2>
          {owned ? (
            <>
              <p>
                {owned.displayName}{" "}
                <span className={`sporg-badge sporg-badge-${owned.status.toLowerCase()}`}>
                  {owned.status.toLowerCase()}
                </span>
              </p>
              <Button asChild variant="outline">
                <Link
                  onClick={() => {
                    if (owned.status === "APPROVED") select(owned.id)
                  }}
                  to={
                    owned.status === "APPROVED"
                      ? "/organizer/organization"
                      : owned.status === "DRAFT"
                        ? "/onboarding/organizer"
                        : "/organizer/verification-pending"
                  }
                >
                  {tr("View application")}
                </Link>
              </Button>
            </>
          ) : (
            <>
              <p>{tr("Apply for your own organization while keeping your memberships.")}</p>
              <Button asChild variant="outline">
                <Link to="/onboarding/organizer">{tr("Start application")}</Link>
              </Button>
            </>
          )}
        </section>
      </div>
      <OrganizerDashboardFrame />
    </OrganizerSurface>
  )
}
