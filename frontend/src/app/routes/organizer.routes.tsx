import { FeatureRoleGuard } from "@/guards/FeatureRoleGuard"
import QuestionDetailPage from "@/features/organizer/questions/pages/QuestionDetailPage"
import IssuerWalletPage from "@/features/shared/wallet/pages/IssuerWalletPage"
import ScopedPermissionsPage from "@/features/organizer/organization/pages/ScopedPermissionsPage"
import VouchersPage from "@/features/organizer/commerce/pages/VouchersPage"
import TalentPage from "@/features/organizer/talent/pages/TalentPage"
import OrganizationPricingPage from "@/features/organizer/commerce/pages/OrganizationPricingPage"
import OrganizationGradingPage from "@/features/organizer/grading/pages/OrganizationGradingPage"
import OrganizationActivityPage from "@/features/organizer/activity/pages/OrganizationActivityPage"
import OrganizationFeedbackPage from "@/features/organizer/feedback/pages/OrganizationFeedbackPage"
import OrganizationAnalyticsPage from "@/features/organizer/analytics/pages/OrganizationAnalyticsPage"
import OrganizationGovernancePage from "@/features/organizer/organization/pages/OrganizationGovernancePage"
import { OrganizerAuthorityGuard } from "@/guards/OrganizerAuthorityGuard"
import { ROUTES } from "@/app/config/appRoutes"
import { AuthGuard } from "@/guards/AuthGuard"
import { OrganizerVerificationGuard } from "@/guards/OrganizerVerificationGuard"
import { RoleGuard } from "@/guards/RoleGuard"
import { LegacyCourseRedirect } from "@/app/routes/routeElements"
import type { RouteObject } from "react-router-dom"
import { lazy } from "react"

const OrganizerPage = lazy(() => import("@/features/organizer/pages/OrganizerHomePage"))
const OrganizerVerificationPendingPage = lazy(
  () => import("@/features/organizer/pages/OrganizerVerificationPendingPage"),
)
const OrganizerCoursesPage = lazy(() => import("@/features/organizer/pages/OrganizerCoursesPage"))
const CourseStudioPage = lazy(() => import("@/features/organizer/pages/CourseStudioPage"))
const QuestionBankPage = lazy(() => import("@/features/organizer/questions/pages/QuestionBankPage"))
const MyQuestionContributionsPage = lazy(
  () => import("@/features/shared/questions/pages/MyQuestionContributionsPage"),
)
const CertificationProgramsPage = lazy(
  () => import("@/features/organizer/certification/pages/CertificationProgramsPage"),
)
const AcceptInvitationPage = lazy(
  () => import("@/features/organizer/organization/pages/AcceptInvitationPage"),
)
const OrganizationWorkspacePage = lazy(
  () => import("@/features/organizer/organization/pages/OrganizationWorkspacePage"),
)
const CertificateDetailPage = lazy(
  () => import("@/features/organizer/certification/pages/CertificateDetailPage"),
)
const OrganizationLibraryPage = lazy(
  () => import("@/features/organizer/library/pages/OrganizationLibraryPage"),
)
const OrganizationAccessPage = lazy(() => import("@/features/organizer/access/pages/OrganizationAccessPage"))

export const organizerRoutes: RouteObject[] = [
  {
    path: "/organizer/grading",
    element: (
      <AuthGuard>
        <OrganizerVerificationGuard>
          <OrganizerAuthorityGuard authority="GRADE_ASSIGNMENTS">
            <OrganizationGradingPage />
          </OrganizerAuthorityGuard>
        </OrganizerVerificationGuard>
      </AuthGuard>
    ),
  },
  { path: "/organizer/paths", element: <LegacyCourseRedirect /> },
  { path: "/organizer/paths/:id", element: <LegacyCourseRedirect /> },
  {
    path: "/organizer/library",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_CONTENT">
              <OrganizationLibraryPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/access",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_CONTENT">
              <OrganizationAccessPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/governance",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_PROFILE">
              <OrganizationGovernancePage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/pricing",
    element: (
      <AuthGuard>
        <OrganizerVerificationGuard>
          <OrganizerAuthorityGuard authority="MANAGE_PRICING">
            <OrganizationPricingPage />
          </OrganizerAuthorityGuard>
        </OrganizerVerificationGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/analytics",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="VIEW_ANALYTICS">
              <OrganizationAnalyticsPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/feedback",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_FEEDBACK">
              <OrganizationFeedbackPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/activity",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizationActivityPage />
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: ROUTES.ORGANIZER_PENDING,
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationPendingPage />
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: ROUTES.ORGANIZER_APP,
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerPage />
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/courses",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_CONTENT">
              <OrganizerCoursesPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/courses/:id",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_CONTENT">
              <CourseStudioPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/questions",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_CONTENT">
              <QuestionBankPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/question-contributions",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizerAuthorityGuard authority="MANAGE_CONTENT">
              <MyQuestionContributionsPage />
            </OrganizerAuthorityGuard>
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/certifications",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <CertificationProgramsPage />
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/invitations/:token/accept",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <AcceptInvitationPage />
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/organization",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <OrganizationWorkspacePage />
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/certificates/:id",
    element: (
      <AuthGuard>
        <RoleGuard allowedRole="ORGANIZER">
          <OrganizerVerificationGuard>
            <CertificateDetailPage />
          </OrganizerVerificationGuard>
        </RoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/questions/:bankId",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["ORGANIZER"]}>
          <QuestionBankPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/questions/:bankId/:questionId",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["ORGANIZER"]}>
          <QuestionDetailPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/wallet",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["ORGANIZER"]}>
          <IssuerWalletPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/permissions",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["ORGANIZER"]}>
          <ScopedPermissionsPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/vouchers",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["ORGANIZER"]}>
          <VouchersPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/organizer/talent",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["ORGANIZER"]}>
          <TalentPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
]
