import MyCertificatesPage from "@/features/learner/certification/pages/MyCertificatesPage"
import { FeatureRoleGuard } from "@/guards/FeatureRoleGuard"
import CommunityPage from "@/features/learner/community/pages/CommunityPage"
import CommunityAttemptPage from "@/features/learner/community/pages/CommunityAttemptPage"
import BattlePage from "@/features/learner/battle/pages/BattlePage"
import PrivacyConnectionsPage from "@/features/learner/talent/pages/PrivacyConnectionsPage"
import LeaderboardPage from "@/features/learner/talent/pages/LeaderboardPage"
import PaymentOrdersPage from "@/features/learner/commerce/pages/PaymentOrdersPage"
import CheckoutPage from "@/features/learner/commerce/pages/CheckoutPage"
import PersonalActivityPage from "@/features/learner/activity/pages/PersonalActivityPage"
import NotificationInboxPage from "@/features/learner/activity/pages/NotificationInboxPage"
import LearningGoalsPage from "@/features/learner/my-space/LearningGoalsPage"
import { ROUTES } from "@/app/config/appRoutes"
import { AuthGuard } from "@/guards/AuthGuard"
import AppShell from "@/layouts/AppShell"
import EligibilityPage from "@/features/learner/eligibility/pages/EligibilityPage"
import CoursePage from "@/features/learner/learning/pages/CoursePage"
import MyLearningPage from "@/features/learner/learning/pages/MyLearningPage"
import AttemptPage from "@/features/learner/practice/pages/AttemptPage"
import { LearnerHomeEntry } from "@/app/routes/routeElements"
import { SharedPlatformSurface } from "@/app/routes/routeElements"
import type { RouteObject } from "react-router-dom"
import { lazy } from "react"

const MyQuestionContributionsPage = lazy(
  () => import("@/features/shared/questions/pages/MyQuestionContributionsPage"),
)

export const learnerRoutes: RouteObject[] = [
  {
    path: "/checkout",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <CheckoutPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: ROUTES.LEARNER_APP,
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <LearnerHomeEntry />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/orders",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <PaymentOrdersPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/payments/return",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <PaymentOrdersPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/learning",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <MyLearningPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/learning/:id",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <CoursePage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/attempts/:id",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <AttemptPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: ROUTES.CHALLENGE,
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <SharedPlatformSurface>
            <BattlePage />
          </SharedPlatformSurface>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: ROUTES.ELIGIBILITY,
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <EligibilityPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/question-banks",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER"]}>
          <AppShell>
            <MyQuestionContributionsPage />
          </AppShell>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/activity",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <AppShell>
            <PersonalActivityPage />
          </AppShell>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/notifications",
    element: (
      <AuthGuard>
        <AppShell>
          <NotificationInboxPage />
        </AppShell>
      </AuthGuard>
    ),
  },
  {
    path: "/app/community",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <SharedPlatformSurface>
            <CommunityPage />
          </SharedPlatformSurface>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/community/attempts/:id",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <SharedPlatformSurface>
            <CommunityAttemptPage />
          </SharedPlatformSurface>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/leaderboard",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <SharedPlatformSurface>
            <LeaderboardPage />
          </SharedPlatformSurface>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/privacy",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <AppShell>
            <PrivacyConnectionsPage />
          </AppShell>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/goals",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <LearningGoalsPage />
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
  {
    path: "/app/certificates",
    element: (
      <AuthGuard>
        <FeatureRoleGuard roles={["LEARNER", "ORGANIZER"]}>
          <AppShell>
            <MyCertificatesPage />
          </AppShell>
        </FeatureRoleGuard>
      </AuthGuard>
    ),
  },
]
