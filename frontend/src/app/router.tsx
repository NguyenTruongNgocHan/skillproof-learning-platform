import { Suspense, Fragment } from "react"
import { useRoutes } from "react-router-dom"
import { useLocale as useUiLocale } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { adminRoutes } from "@/app/routes/admin.routes"
import { learnerRoutes } from "@/app/routes/learner.routes"
import { organizerRoutes } from "@/app/routes/organizer.routes"
import { publicRoutes } from "@/app/routes/public.routes"
import { RouteLoadingFrame } from "@/app/routes/routeElements"
import ScrollToRoute from "@/layouts/ScrollToRoute"

const routeDefinitions = [
  ...publicRoutes,
  ...learnerRoutes,
  ...organizerRoutes,
  ...adminRoutes,
]

/** Application route composition. Route definitions are grouped by audience in ./routes. */
export function AppRouter() {
  useUiLocale()

  const { user } = useAuth()
  const { organization } = useOrganizationContext()
  const routeElement = useRoutes(routeDefinitions)

  return (
    <>
      <ScrollToRoute />
      <Suspense fallback={<RouteLoadingFrame />}>
        <Fragment key={`${user?.id ?? "guest"}:${organization?.id ?? "none"}`}>
          {routeElement}
        </Fragment>
      </Suspense>
    </>
  )
}
