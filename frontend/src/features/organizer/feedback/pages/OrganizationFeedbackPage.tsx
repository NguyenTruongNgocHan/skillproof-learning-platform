import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"

export default function OrganizationFeedbackPage() {
  useUiLocale()
  return <OrganizerSurface title={tr("Learner feedback")} description={tr("Course and organization review APIs are not available in the current backend.")} authority="MANAGE_CONTENT">
    <p role="status">{tr("The backend does not expose learner feedback listing, organization replies or review reports. This screen does not call the former /organizations/{id}/feedback routes.")}</p>
  </OrganizerSurface>
}
