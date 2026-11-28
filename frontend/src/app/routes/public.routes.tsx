import ActivateAccessPage from "@/features/shared/access/pages/ActivateAccessPage"
import PublicResourcePage from "@/features/shared/public/library/pages/PublicResourcePage"
import ResourceCatalogPage from "@/features/shared/public/library/pages/ResourceCatalogPage"
import PublicOrganizationPage from "@/features/shared/public/organization/pages/PublicOrganizationPage"
import CourseCatalogPage from "@/features/learner/discovery/courses/pages/CourseCatalogPage"
import PublicCourseDetailPage from "@/features/learner/discovery/courses/pages/PublicCourseDetailPage"
import { ROUTES } from "@/app/config/appRoutes"
import { AuthGuard } from "@/guards/AuthGuard"
import { GuestGuard } from "@/guards/GuestGuard"
import { RoleGuard } from "@/guards/RoleGuard"
import { Navigate } from "react-router-dom"
import VerifyPage from "@/features/shared/public/certificates/pages/VerifyPage"
import NotFoundPage from "@/features/shared/marketing/pages/NotFoundPage"
import PrivacyPage from "@/features/shared/marketing/pages/PrivacyPage"
import TermsPage from "@/features/shared/marketing/pages/TermsPage"
import ForgotPasswordPage from "@/features/shared/auth/pages/ForgotPasswordPage"
import LoginPage from "@/features/shared/auth/pages/LoginPage"
import OAuthCallbackPage from "@/features/shared/auth/pages/OAuthCallbackPage"
import RegisterPage from "@/features/shared/auth/pages/RegisterPage"
import ResetPasswordPage from "@/features/shared/auth/pages/ResetPasswordPage"
import VerifyEmailPage from "@/features/shared/auth/pages/VerifyEmailPage"
import LearnerOnboardingPage from "@/features/learner/profile/pages/LearnerOnboardingPage"
import PublicCredentialsPage from "@/features/shared/public/certificates/pages/PublicCredentialsPage"
import ProfilePage from "@/features/shared/profile/pages/ProfilePage"
import PracticeHubPage from "@/features/shared/public/practice/pages/PracticeHubPage"
import { HomeEntry } from "@/app/routes/routeElements"
import { LegacyCourseDetailRedirect } from "@/app/routes/routeElements"
import type { RouteObject } from "react-router-dom"
import { lazy } from "react"

const OrganizerOnboardingPage = lazy(
  () => import("@/features/organizer/pages/OrganizerOnboardingPage"),
)

export const publicRoutes: RouteObject[] = [
  { path: "/organizations/:id", element: <PublicOrganizationPage /> },
  { path: "/credentials", element: <PublicCredentialsPage /> },
  { path: "/catalog", element: <CourseCatalogPage /> },
  { path: "/catalog/:id", element: <PublicCourseDetailPage /> },
  { path: "/resources", element: <ResourceCatalogPage /> },
  { path: "/resources/:id", element: <PublicResourcePage /> },
  { path: ROUTES.HOME, element: <HomeEntry /> },
  { path: ROUTES.COMMUNITY, element: <Navigate to="/app/community" replace /> },
  { path: ROUTES.VERIFY_CERT, element: <VerifyPage /> },
  { path: `${ROUTES.VERIFY_CERT}/:certificateId`, element: <VerifyPage /> },
  { path: ROUTES.EXPLORE, element: <Navigate to="/catalog" replace /> },
  { path: ROUTES.LEARNING_PATHS, element: <Navigate to="/catalog" replace /> },
  { path: "/learning-paths/:id", element: <LegacyCourseDetailRedirect /> },
  { path: ROUTES.PRACTICE, element: <PracticeHubPage /> },
  { path: ROUTES.CERTIFICATIONS, element: <Navigate to="/verify" replace /> },
  { path: ROUTES.PRIVACY, element: <PrivacyPage /> },
  { path: ROUTES.TERMS, element: <TermsPage /> },
  { path: ROUTES.LOGIN, element: <GuestGuard>
                <LoginPage />
              </GuestGuard> },
  { path: ROUTES.REGISTER, element: <GuestGuard>
                <RegisterPage />
              </GuestGuard> },
  { path: ROUTES.FORGOT_PASSWORD, element: <GuestGuard>
                <ForgotPasswordPage />
              </GuestGuard> },
  { path: ROUTES.RESET_PASSWORD, element: <ResetPasswordPage /> },
  { path: "/oauth/callback", element: <OAuthCallbackPage /> },
  { path: "/profile", element: <AuthGuard>
                <ProfilePage />
              </AuthGuard> },
  { path: ROUTES.VERIFY_EMAIL, element: <VerifyEmailPage /> },
  { path: ROUTES.ONBOARDING_LEARNER, element: <AuthGuard>
                <RoleGuard allowedRole="LEARNER">
                  <LearnerOnboardingPage />
                </RoleGuard>
              </AuthGuard> },
  { path: ROUTES.ONBOARDING_ORGANIZER, element: <AuthGuard>
                <RoleGuard allowedRole="ORGANIZER">
                  <OrganizerOnboardingPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/activate-access", element: <ActivateAccessPage /> },
  { path: "*", element: <NotFoundPage /> },
]
