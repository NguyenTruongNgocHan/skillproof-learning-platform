import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { tx, useLocale } from "@/locales/index"
import "@/features/shared/organization/styles/workspace.css"
import "@/styles/platform.css"
import { getNavForRole } from "@/app/config/navigation"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import AppSidebar from "@/layouts/AppSidebar"
import AppTopbar from "@/layouts/AppTopbar"
import MobileDrawer from "@/layouts/MobileDrawer"
import type { ReactNode } from "react"
import { useState, useEffect, type CSSProperties } from "react"
import { useLocation } from "react-router-dom"
import { AppShellContext } from "@/layouts/AppShellContext"
import LearnerAssistant from "@/features/learner/assistant/LearnerAssistant"

interface AppShellProps {
  children: ReactNode
}

export default function AppShell({ children }: AppShellProps) {
  useUiLocale()

  useLocale()
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [collapsed, setCollapsed] = useState(() => {
    try {
      return localStorage.getItem("skillproof.sidebar-collapsed") === "true"
    } catch {
      return false
    }
  })
  function toggleSidebar() {
    setCollapsed((previous) => {
      const next = !previous
      try {
        localStorage.setItem("skillproof.sidebar-collapsed", String(next))
      } catch {
        /* UI preference only. */
      }
      return next
    })
  }
  const location = useLocation()
  const { user } = useAuth()
  useEffect(() => {
    setSidebarOpen(false)
  }, [location.pathname])

  const { grants, loading, error, hasAny, isOwner } = useOrganizationContext()
  const navItems = (user ? getNavForRole(user.role) : []).filter((item) => {
    if (user?.role !== "ORGANIZER") return true
    // Keep navigation visible during access verification; route guards block content.
    if (loading || error) return true
    if (
      [
        "/organizer/paths",
        "/organizer/courses",
        "/organizer/questions",
        "/organizer/library",
        "/organizer/access",
      ].includes(item.path)
    )
      return grants.includes("MANAGE_CONTENT")
    if (item.path === "/organizer/permissions") return isOwner
    if (item.path === "/organizer/talent") return hasAny("TALENT_DISCOVER")
    if (item.path === "/organizer/vouchers") return hasAny("PRICING_MANAGE")
    if (item.path === "/organizer/pricing") return grants.includes("MANAGE_PRICING")
    if (item.path === "/organizer/grading") return grants.includes("GRADE_ASSIGNMENTS")
    if (item.path === "/organizer/analytics") return grants.includes("VIEW_ANALYTICS")
    if (item.path === "/organizer/feedback") return grants.includes("MANAGE_FEEDBACK")
    if (item.path === "/organizer/governance") return grants.includes("MANAGE_PROFILE")
    if (item.path === "/organizer/certifications") return grants.includes("ISSUE_CERTIFICATES")
    return true
  })
  const currentItem = [...navItems]
    .sort((a, b) => b.path.length - a.path.length)
    .find(
      (item) =>
        location.pathname === item.path ||
        (item.path !== "/admin" &&
          item.path !== "/organizer" &&
          item.path !== "/app" &&
          location.pathname.startsWith(item.path + "/")) ||
        (item.path === "/organizer/certifications" &&
          location.pathname.startsWith("/organizer/certificates/")),
    )
  const pageTitle = tx(currentItem?.label ?? "Dashboard")

  if (!user) return null

  return (
    <AppShellContext.Provider value={pageTitle}>
      <div
        className={`app-shell organizer-shell${collapsed ? " is-sidebar-collapsed" : ""}`}
        style={{ "--organizer-sidebar-width": collapsed ? "76px" : "240px" } as CSSProperties}
      >
        <a className="sr-only focus:not-sr-only" href="#workspace-content">
          {tr("Skip to content")}
        </a>
        <aside className="app-sidebar-desktop">
          <AppSidebar items={navItems} collapsed={collapsed} onToggle={toggleSidebar} />
        </aside>
        <MobileDrawer open={sidebarOpen} onClose={() => setSidebarOpen(false)} items={navItems} />
        <div className="app-shell-content">
          <AppTopbar
            onMenuToggle={() => {
              if (window.matchMedia("(min-width: 768px)").matches) toggleSidebar()
              else setSidebarOpen(true)
            }}
            pageTitle={pageTitle}
            user={user}
          />
          <main id="workspace-content" className="app-main" tabIndex={-1}>
            {children}
          </main>
        </div>
      </div>
      {user.role === "LEARNER" && <LearnerAssistant />}
    </AppShellContext.Provider>
  )
}
