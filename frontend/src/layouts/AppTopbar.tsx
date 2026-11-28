import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import LanguageSwitcher from "@/components/ui/LanguageSwitcher"
import { NotificationButton } from "@/features/shared/operations/components/NotificationButton"
import { Link, useLocation } from "react-router-dom"
import type { User } from "@/features/shared/auth/types/auth.types"
import OrganizationSwitcher from "@/features/shared/organization/components/OrganizationSwitcher"
import UserMenu from "@/layouts/UserMenu"
import ThemeSwitcher from "@/components/ui/ThemeSwitcher"
import { Menu } from "lucide-react"
import "@/styles/app-shell.css"

interface AppTopbarProps {
  onMenuToggle: () => void
  pageTitle: string
  user: User
}
export default function AppTopbar({ onMenuToggle, pageTitle, user }: AppTopbarProps) {
  useUiLocale()

  const location = useLocation()
  const inCourse =
    user.role === "ORGANIZER" && /^\/organizer\/courses\/[^/]+$/.test(location.pathname)
  return (
    <header className="app-topbar">
      <div className="app-topbar__left">
        <button
          className="app-menu-trigger app-topbar__menu"
          type="button"
          aria-label={tr("Open navigation")}
          onClick={onMenuToggle}
        >
          <Menu width={20} height={20} />
        </button>
        {user.role === "ORGANIZER" ? (
          <nav className="organizer-breadcrumb" aria-label={tr("Breadcrumb")}>
            <Link to="/organizer">{tr("Workspace")}</Link>
            <span aria-hidden="true">/</span>
            {inCourse ? (
              <>
                <Link to="/organizer/courses">{tr("Courses")}</Link>
                <span aria-hidden="true">/</span>
                <span aria-current="page">{tr("Studio")}</span>
              </>
            ) : (
              <span aria-current="page">{pageTitle}</span>
            )}
          </nav>
        ) : (
          <span className="app-topbar__title" title={pageTitle}>
            {pageTitle}
          </span>
        )}
      </div>
      <div className="app-topbar__actions">
        {user.role === "ORGANIZER" && (
          <>
            <NotificationButton allTo="/organizer/activity" />
            <OrganizationSwitcher />
          </>
        )}
        {user.role === "LEARNER" && <NotificationButton allTo="/app/notifications" />}
        {user.role === "ADMIN" && <NotificationButton allTo="/app/notifications" />}
        <div className="app-topbar__language"><LanguageSwitcher /></div>
        <ThemeSwitcher />
        <UserMenu user={user} />
      </div>
    </header>
  )
}
