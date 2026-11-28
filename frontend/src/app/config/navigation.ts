import type { UserRole } from "@/features/shared/auth/types/auth.types"
import type { LucideIcon } from "lucide-react"
import { Award, BookOpen, CreditCard, LayoutDashboard, LibraryBig, ListChecks, UserRound } from "lucide-react"
import { LEARNER_MY_SPACE_NAV } from "@/features/learner/my-space/navigation"

export interface NavItem {
  label: string
  path: string
  icon: LucideIcon
  section: string
  badge?: number
}

export const LEARNER_NAV: NavItem[] = LEARNER_MY_SPACE_NAV

export const ORGANIZER_NAV: NavItem[] = [
  { section: "Home", label: "Overview", path: "/organizer", icon: LayoutDashboard },
  { section: "Courses and learning", label: "Courses", path: "/organizer/courses", icon: BookOpen },
  { section: "Courses and learning", label: "Course question authoring", path: "/organizer/questions", icon: ListChecks },
  { section: "Courses and learning", label: "Resource library", path: "/organizer/library", icon: LibraryBig },
  { section: "Courses and learning", label: "Assignment grading", path: "/organizer/grading", icon: ListChecks },
  { section: "Organization", label: "Organization & team", path: "/organizer/organization", icon: UserRound },
  { section: "Organization", label: "Verification & issuer", path: "/organizer/governance", icon: Award },
  { section: "Organization", label: "Learner access", path: "/organizer/access", icon: UserRound },
  { section: "Organization", label: "Resource permissions", path: "/organizer/permissions", icon: UserRound },
  { section: "Learners and insights", label: "Reach & analytics", path: "/organizer/analytics", icon: LayoutDashboard },
  { section: "Learners and insights", label: "Learner feedback", path: "/organizer/feedback", icon: ListChecks },
  { section: "Learners and insights", label: "Activity & notifications", path: "/organizer/activity", icon: ListChecks },
  { section: "Learners and insights", label: "Talent discovery", path: "/organizer/talent", icon: UserRound },
  { section: "Commerce", label: "Pricing & promotions", path: "/organizer/pricing", icon: ListChecks },
  { section: "Commerce", label: "Vouchers", path: "/organizer/vouchers", icon: ListChecks },
  { section: "Credentials and blockchain", label: "Certifications", path: "/organizer/certifications", icon: Award },
  { section: "Credentials and blockchain", label: "Issuer wallet", path: "/organizer/wallet", icon: Award },
  { section: "Platform", label: "Community", path: "/app/community", icon: LibraryBig },
  { section: "Platform", label: "Battle arena", path: "/app/challenge", icon: ListChecks },
  { section: "Platform", label: "Leaderboard", path: "/app/leaderboard", icon: Award },
  { section: "Account", label: "Identity & profile", path: "/profile", icon: UserRound },
]

export const ADMIN_NAV: NavItem[] = [
  { section: "Home", label: "Overview", path: "/admin", icon: LayoutDashboard },
  { section: "Accounts", label: "Accounts", path: "/admin/accounts", icon: UserRound },
  { section: "Commerce", label: "Refund review", path: "/admin/refunds", icon: CreditCard },
  { section: "Review queues", label: "Application review", path: "/admin/organizations", icon: ListChecks },
  { section: "Review queues", label: "Organization governance", path: "/admin/organization-status", icon: UserRound },
  { section: "Review queues", label: "Course review", path: "/admin/course-review", icon: BookOpen },
  { section: "Review queues", label: "Course moderation", path: "/admin/courses", icon: BookOpen },
  { section: "Review queues", label: "Question contribution review", path: "/admin/question-contributions", icon: ListChecks },
  { section: "Review queues", label: "Resource review", path: "/admin/library", icon: LibraryBig },
  { section: "Review queues", label: "Feedback moderation", path: "/admin/feedback", icon: ListChecks },
  { section: "Credentials and blockchain", label: "Certificate governance", path: "/admin/certificates", icon: Award },
  { section: "Credentials and blockchain", label: "Issuer review", path: "/admin/issuers", icon: Award },
  { section: "Credentials and blockchain", label: "Issuer wallet approvals", path: "/admin/wallets", icon: Award },
  { section: "Credentials and blockchain", label: "Blockchain operations", path: "/admin/proofs", icon: ListChecks },
  { section: "Realtime and community", label: "Battle moderation", path: "/admin/battles", icon: ListChecks },
  { section: "Realtime and community", label: "Community reports", path: "/admin/community", icon: ListChecks },
  { section: "Configuration", label: "Domains and skills", path: "/admin/taxonomy", icon: ListChecks },
  { section: "Account", label: "Identity & profile", path: "/profile", icon: UserRound },
  { section: "Account", label: "Notifications", path: "/app/notifications", icon: ListChecks },
]

export function getNavForRole(role: UserRole): NavItem[] {
  switch (role) {
    case "LEARNER":
      return LEARNER_NAV
    case "ORGANIZER":
      return ORGANIZER_NAV
    case "ADMIN":
      return ADMIN_NAV
  }
}
