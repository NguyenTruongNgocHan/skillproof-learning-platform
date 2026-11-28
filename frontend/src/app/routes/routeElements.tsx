import type { ReactNode } from "react"
import { Navigate, useLocation, useParams } from "react-router-dom"
import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { getNextRouteForUserState } from "@/features/shared/auth/utils/authFlow"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import LandingPage from "@/features/shared/marketing/pages/LandingPage"
import LearnerHomePage from "@/features/learner/discovery/pages/LearnerHomePage"
import LearnerExploreLayout from "@/features/learner/discovery/components/LearnerExploreLayout"
import AppShell from "@/layouts/AppShell"
import { OnboardingGuard } from "@/guards/OnboardingGuard"

export function HomeEntry() {
  const { user } = useAuth()
  return user ? <Navigate to={getNextRouteForUserState(user)} replace /> : <LandingPage />
}

export function LearnerHomeEntry() {
  const { user } = useAuth()
  return user?.role === "LEARNER" ? (
    <OnboardingGuard>
      <LearnerHomePage />
    </OnboardingGuard>
  ) : (
    <LearnerHomePage />
  )
}

export function SharedPlatformSurface({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  if (user?.role === "LEARNER" || user?.role === "ORGANIZER") {
    return <LearnerExploreLayout>{children}</LearnerExploreLayout>
  }
  return <AppShell>{children}</AppShell>
}

export function RouteLoadingFrame() {
  useUiLocale()

  const { user } = useAuth()
  const { pathname } = useLocation()
  if (user?.role === "ORGANIZER" && pathname.startsWith("/organizer")) {
    return (
      <OrganizerSurface title={tr("Loading workspace…")}>
        <section className="sporg-card" role="status" aria-busy="true">
          <p>{tr("Loading this page…")}</p>
          <div className="sporg-skeleton" aria-hidden="true" />
        </section>
      </OrganizerSurface>
    )
  }
  return (
    <main className="sporg" role="status">
      {tr("Loading workspace…")}
    </main>
  )
}

export function LegacyCourseRedirect() {
  useUiLocale()
  const { pathname } = useLocation()
  return <Navigate to={pathname.replace("/organizer/paths", "/organizer/courses")} replace />
}

export function LegacyCourseDetailRedirect() {
  const { id } = useParams()
  return <Navigate to={id ? `/catalog/${id}` : "/catalog"} replace />
}
