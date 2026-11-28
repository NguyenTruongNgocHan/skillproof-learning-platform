import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"
import { ArrowRight, BookOpen, ChevronDown, Compass, Search, Swords, X } from "lucide-react"
import { useEffect, useRef, useState, type FormEvent } from "react"
import { Link, useLocation, useNavigate } from "react-router-dom"
import BrandLogo from "@/components/ui/BrandLogo"
import LanguageSwitcher from "@/components/ui/LanguageSwitcher"
import ThemeSwitcher from "@/components/ui/ThemeSwitcher"
import UserMenu from "@/layouts/UserMenu"
import { NotificationButton } from "@/features/shared/operations/components/NotificationButton"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import "../styles/learner-explore.css"

const menus = [
  { label: "Courses", icon: BookOpen, routes: ["/catalog", "/resources", "/credentials"], items: [{ label: "Explore courses", to: "/catalog" }, { label: "Learning resources", to: "/resources" }, { label: "Issued certificates", to: "/credentials" }] },
  { label: "Practice", icon: Compass, routes: ["/practice", "/app/community"], items: [{ label: "Practice hub", to: "/practice" }, { label: "Community", to: "/app/community" }] },
  { label: "Compete", icon: Swords, routes: ["/app/challenge", "/app/leaderboard"], items: [{ label: "Battle arena", to: "/app/challenge" }, { label: "Leaderboard", to: "/app/leaderboard" }] },
]
type SearchResult = { courses?: { content?: { id: string; title: string; summary?: string }[] }; resources?: { content?: { id: string; title?: string; name?: string }[] }; practices?: { content?: { id: string; title?: string; name?: string }[] } }

export default function LearnerExploreHeader() {
  useUiLocale()
  const { user } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const [openMenu, setOpenMenu] = useState<string | null>(null)
  const [query, setQuery] = useState("")
  const [results, setResults] = useState<SearchResult | null>(null)
  const [searching, setSearching] = useState(false)
  const [searchError, setSearchError] = useState(false)
  const root = useRef<HTMLElement>(null)
  const searchInput = useRef<HTMLInputElement>(null)
  useEffect(() => { setOpenMenu(null); setResults(null) }, [location.pathname])
  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") { event.preventDefault(); searchInput.current?.focus() }
      if (event.key === "Escape") { setOpenMenu(null); searchInput.current?.blur(); setResults(null) }
    }
    const onPointer = (event: PointerEvent) => { if (!root.current?.contains(event.target as Node)) setOpenMenu(null) }
    window.addEventListener("keydown", onKey); window.addEventListener("pointerdown", onPointer)
    return () => { window.removeEventListener("keydown", onKey); window.removeEventListener("pointerdown", onPointer) }
  }, [])

  async function submitSearch(event: FormEvent) {
    event.preventDefault()
    const normalized = query.trim()
    if (normalized.length < 2) { setSearchError(true); setResults(null); return }
    setSearching(true); setSearchError(false)
    try {
      const q = encodeURIComponent(normalized)
      const [courses, resources, practices] = await Promise.all([
        apiClient.get<Record<string, unknown>[]>(`/courses?q=${q}&limit=5&offset=0`),
        apiClient.get<Record<string, unknown>[]>(`/library/resources?q=${q}&limit=5`),
        apiClient.get<Record<string, unknown>[]>(`/community/content?q=${q}&limit=5`),
      ])
      setResults({
        courses: { content: courses.map((row) => ({ id: String(row.course_id ?? row.id ?? ""), title: String(row.title ?? ""), summary: String(row.summary ?? "") })) },
        resources: { content: resources.map((row) => ({ id: String(row.id ?? ""), title: String(row.title ?? "") })) },
        practices: { content: practices.map((row) => ({ id: String(row.id ?? ""), title: String(row.title ?? "") })) },
      })
    }
    catch { setSearchError(true); setResults(null) }
    finally { setSearching(false) }
  }

  const activeMenu = menus.find((menu) => menu.routes.some((route) => location.pathname === route || location.pathname.startsWith(`${route}/`)))
  const rows = [
    ...(results?.courses?.content ?? []).map((item) => ({ ...item, type: tr("Khóa học"), to: `/catalog/${item.id}` })),
    ...(results?.resources?.content ?? []).map((item) => ({ ...item, title: item.title ?? item.name ?? "", type: tr("Học liệu"), to: `/resources/${item.id}` })),
    ...(results?.practices?.content ?? []).map((item) => ({ ...item, title: item.title ?? item.name ?? "", type: tr("Luyện tập"), to: "/app/community" })),
  ]
  if (!user) return null

  return <header className="learner-explore-header" ref={root}>
    <div className="learner-explore-header__brand"><BrandLogo to="/app" /></div>
    <nav className="learner-explore-nav" aria-label={tr("Learner navigation")} onMouseLeave={() => setOpenMenu(null)}>
      <Link className={`learner-explore-nav__home${location.pathname === "/app" ? " is-active" : ""}`} aria-current={location.pathname === "/app" ? "page" : undefined} to="/app"><Compass size={17}/>{tr("Discover")}</Link>
      {menus.map(({ label, icon: Icon, items }) => <div className="learner-nav-menu" key={label} onMouseEnter={() => setOpenMenu(label)} onFocus={() => setOpenMenu(label)}>
        <button className={`learner-nav-menu__trigger${openMenu === label || activeMenu?.label === label ? " is-active" : ""}`} type="button" aria-expanded={openMenu === label} onClick={() => setOpenMenu(openMenu === label ? null : label)}><Icon size={17}/>{tr(label)}<ChevronDown size={14}/></button>
        {openMenu === label && <div className="learner-nav-menu__panel">{items.map((item) => <Link key={item.to} to={item.to} className={location.pathname === item.to ? "is-current" : ""}>{tr(item.label)}<ArrowRight size={14}/></Link>)}</div>}
      </div>)}
    </nav>
    <div className="learner-explore-header__actions">
      <form className="learner-global-search" role="search" onSubmit={(event) => void submitSearch(event)}>
        <Search size={17}/>
        <input ref={searchInput} value={query} onChange={(event)=>{setQuery(event.target.value);setResults(null);setSearchError(false)}} placeholder={tr("Tìm khóa học, học liệu, luyện tập...")} aria-label={tr("Tìm kiếm toàn hệ thống")} />
        {query && <button type="button" className="learner-global-search__clear" aria-label={tr("Xóa")} onClick={()=>{setQuery("");setResults(null);setSearchError(false)}}><X size={15}/></button>}
        {query.length === 0 && <kbd>⌘ K</kbd>}
        <button className="learner-global-search__submit" type="submit" disabled={searching}>{searching ? tr("Đang tìm...") : <Search size={16}/>}</button>
        {(results || searchError) && <div className="learner-global-search__results" role="status">
          {searchError && <p role="alert">{query.trim().length<2?tr("Nhập ít nhất 2 ký tự để tìm kiếm."):tr("Không thể tìm kiếm lúc này. Vui lòng thử lại.")}</p>}
          {results && (rows.length ? rows.map((row)=><button type="button" key={`${row.type}-${row.id}`} onClick={()=>{setResults(null);setQuery("");navigate(row.to)}}><span><small>{row.type}</small><strong>{row.title}</strong></span><ArrowRight size={16}/></button>) : <p>{tr("Không tìm thấy nội dung phù hợp.")}</p>)}
        </div>}
      </form>
      <NotificationButton allTo="/app/notifications" />
      <LanguageSwitcher /><ThemeSwitcher /><UserMenu user={user}/>
    </div>
  </header>
}
