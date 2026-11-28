import type { NavItem } from "@/app/config/navigation"
import { Award, Bell, BookOpen, LayoutDashboard, ListChecks, Target, UserRound } from "lucide-react"

/** Private learner workspace links. Public discovery links live in the learner header instead. */
export const LEARNER_MY_SPACE_NAV: NavItem[] = [
  { section: "My Space", label: "Profile", path: "/profile", icon: UserRound },
  { section: "My Space", label: "My learning", path: "/app/learning", icon: BookOpen },
  { section: "My Space", label: "Learning goals", path: "/app/goals", icon: Target },
  { section: "My Space", label: "Notifications", path: "/app/notifications", icon: Bell },
  { section: "Learning activity", label: "My question contributions", path: "/app/question-banks", icon: ListChecks },
  { section: "Achievements", label: "My certificates", path: "/app/certificates", icon: Award },
  { section: "Achievements", label: "Certificate eligibility", path: "/app/eligibility", icon: ListChecks },
  { section: "Payments", label: "Payment orders", path: "/app/orders", icon: ListChecks },
  { section: "Account activity", label: "My platform activity", path: "/app/activity", icon: LayoutDashboard },
  { section: "Account activity", label: "Privacy and connections", path: "/app/privacy", icon: UserRound },
]
