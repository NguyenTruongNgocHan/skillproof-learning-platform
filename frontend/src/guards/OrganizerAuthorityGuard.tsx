import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import type { ReactNode } from "react"
import type { Authority } from "@/features/shared/organization/types/organization.types"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
export function OrganizerAuthorityGuard({
  authority,
  children,
}: {
  authority: Authority
  children: ReactNode
}) {
  useUiLocale()

  const { grants } = useOrganizationContext()
  if (!grants.includes(authority))
    return (
      <OrganizerSurface title={tr("Permission required")} authority={authority}>
        <span />
      </OrganizerSurface>
    )
  return children
}
