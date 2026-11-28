import TaxonomyPage from "@/features/admin/pages/TaxonomyPage"
import { FeatureRoleGuard } from "@/guards/FeatureRoleGuard"
import IssuerWalletPage from "@/features/shared/wallet/pages/IssuerWalletPage"
import OperationsReviewPage from "@/features/admin/pages/OperationsReviewPage"
import AdminCourseModerationPage from "@/features/admin/pages/AdminCourseModerationPage"
import AdminCertificateGovernancePage from "@/features/admin/pages/AdminCertificateGovernancePage"
import AdminOrganizationStatusPage from "@/features/admin/pages/AdminOrganizationStatusPage"
import AdminLibraryReviewPage from "@/features/admin/pages/AdminLibraryReviewPage"
import AdminFeedbackModerationPage from "@/features/admin/pages/AdminFeedbackModerationPage"
import AdminQuestionContributionsPage from "@/features/admin/pages/AdminQuestionContributionsPage"
import AdminIssuerReviewPage from "@/features/admin/pages/AdminIssuerReviewPage"
import { ROUTES } from "@/app/config/appRoutes"
import { AuthGuard } from "@/guards/AuthGuard"
import { RoleGuard } from "@/guards/RoleGuard"
import AdminPage from "@/features/admin/pages/AdminPage"
import AdminCourseReviewPage from "@/features/admin/pages/AdminCourseReviewPage"
import AdminAccountsPage from "@/features/admin/pages/AdminAccountsPage"
import AdminRefundsPage from "@/features/admin/pages/AdminRefundsPage"
import type { RouteObject } from "react-router-dom"
import { lazy } from "react"

const AdminOrganizationReviewPage = lazy(
  () => import("@/features/admin/pages/AdminOrganizationReviewPage"),
)

export const adminRoutes: RouteObject[] = [
  { path: "/admin/library", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminLibraryReviewPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/organization-status", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminOrganizationStatusPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/certificates", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminCertificateGovernancePage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/issuers", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminIssuerReviewPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/feedback", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminFeedbackModerationPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/question-contributions", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminQuestionContributionsPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/courses", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminCourseModerationPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/course-review", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminCourseReviewPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/accounts", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminAccountsPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/refunds", element: <AuthGuard>
                <FeatureRoleGuard roles={["ADMIN"]}>
                  <AdminRefundsPage />
                </FeatureRoleGuard>
              </AuthGuard> },
  { path: "/admin/organizations", element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminOrganizationReviewPage />
                </RoleGuard>
              </AuthGuard> },
  { path: ROUTES.ADMIN, element: <AuthGuard>
                <RoleGuard allowedRole="ADMIN">
                  <AdminPage />
                </RoleGuard>
              </AuthGuard> },
  { path: "/admin/wallets", element: <AuthGuard>
                <FeatureRoleGuard roles={["ADMIN"]}>
                  <IssuerWalletPage admin />
                </FeatureRoleGuard>
              </AuthGuard> },
  { path: "/admin/battles", element: <AuthGuard>
                <FeatureRoleGuard roles={["ADMIN"]}>
                  <OperationsReviewPage kind="battles" />
                </FeatureRoleGuard>
              </AuthGuard> },
  { path: "/admin/community", element: <AuthGuard>
                <FeatureRoleGuard roles={["ADMIN"]}>
                  <OperationsReviewPage kind="community" />
                </FeatureRoleGuard>
              </AuthGuard> },
  { path: "/admin/proofs", element: <AuthGuard>
                <FeatureRoleGuard roles={["ADMIN"]}>
                  <OperationsReviewPage kind="proofs" />
                </FeatureRoleGuard>
              </AuthGuard> },
  { path: "/admin/taxonomy", element: <AuthGuard>
                <FeatureRoleGuard roles={["ADMIN"]}>
                  <TaxonomyPage />
                </FeatureRoleGuard>
              </AuthGuard> },
]
