import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { tx, useLocale } from "@/locales/index"
import { Fragment } from "react"
import { Link, useLocation } from "react-router-dom"
import { Building2, PanelLeftClose, PanelLeftOpen } from "lucide-react"
import BrandLogo from "@/components/ui/BrandLogo"
import LanguageSwitcher from "@/components/ui/LanguageSwitcher"
import type { NavItem } from "@/app/config/navigation"
export function WorkspaceSidebar({
  items,
  collapsed = false,
  toggle,
  home,
}: {
  items: NavItem[]
  collapsed?: boolean
  toggle?: () => void
  home: string
}) {
  useUiLocale()

  useLocale()
  const location = useLocation()
  return (
    <div className={`organizer-sidebar${collapsed ? " is-collapsed" : ""}`}>
      <header>
        {collapsed ? (
          <Link
            to={home}
            aria-label={tr("SkillProof workspace")}
            className="organizer-sidebar-mark"
          >
            <Building2 size={22} />
          </Link>
        ) : (
          <BrandLogo to={home} />
        )}
        {toggle && (
          <button
            onClick={toggle}
            aria-label={collapsed ? tr("Expand sidebar") : tr("Collapse sidebar")}
            title={collapsed ? tr("Expand sidebar") : tr("Collapse sidebar")}
          >
            {collapsed ? <PanelLeftOpen size={17} /> : <PanelLeftClose size={17} />}
          </button>
        )}
      </header>
      {!collapsed && <div className="workspace-sidebar-locale"><LanguageSwitcher /></div>}
      <nav aria-label={tr("Workspace navigation")}>
        {items.map((item, index) => {
          const Icon = item.icon
          const sectionStart = index === 0 || items[index - 1].section !== item.section
          const active =
            location.pathname === item.path ||
            (item.path !== home && location.pathname.startsWith(item.path + "/")) ||
            (item.path === "/organizer/certifications" &&
              location.pathname.startsWith("/organizer/certificates/"))
          return (
            <Fragment key={item.path}>
              {sectionStart && !collapsed && (
                <p className={`organizer-sidebar-section${index === 0 ? " is-first" : ""}`}>
                  {tx(item.section)}
                </p>
              )}
              <Link
                to={item.path}
                aria-current={active ? "page" : undefined}
                title={collapsed ? tx(item.label) : undefined}
              >
                <Icon size={18} />
                {!collapsed && <span>{tx(item.label)}</span>}
              </Link>
            </Fragment>
          )
        })}
      </nav>
      {!collapsed && (
        <footer>
          <span className="organizer-sidebar-dot" /> {tr("SkillProof workspace")}
        </footer>
      )}
    </div>
  )
}
