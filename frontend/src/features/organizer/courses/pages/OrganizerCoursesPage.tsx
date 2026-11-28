import { t as tr, useLocale as useUiLocale } from "@/locales/index"
import Pagination from "@/components/ui/Pagination"
import { useCallback, useState } from "react"
import { Link, useNavigate } from "react-router-dom"
import { BookOpen, Plus, Search } from "lucide-react"
import { OrganizerSurface } from "@/features/shared/organization/components/OrganizerSurface"
import { useOrganizationContext } from "@/features/shared/organization/providers/OrganizationProvider"
import { useAction, useRemote } from "@/hooks/useRemote"
import Button from "@/components/ui/Button"
import Input from "@/components/ui/Input"
import WorkspaceDialog from "@/features/shared/organization/components/WorkspaceDialog"
import { ActionNotice, RemoteState } from "@/components/ui/RemoteState"
import { courseApi } from "../../../shared/course/api/courseApi"
export default function OrganizerCoursesPage() {
  useUiLocale()

  const { organization, grants, can } = useOrganizationContext()
  const org = organization?.id ?? ""
  const [search, setSearch] = useState("")
  const [page, setPage] = useState(0)
  const remote = useRemote(
    useCallback(
      () =>
        grants.includes("MANAGE_CONTENT")
          ? courseApi.search(org, search, page)
          : Promise.resolve(null),
      [org, grants, search, page],
    ),
  )
  const action = useAction(remote.reload)
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState({ slug: "", title: "", summary: "" })
  return (
    <OrganizerSurface
      title={tr("Courses")}
      description={tr("Create, organize and publish learning for your organization.")}
      authority="MANAGE_CONTENT"
    >
      <div className="sporg-toolbar">
        <label className="sporg-search">
          <Search size={16} />
          <input
            aria-label={tr("Search courses")}
            placeholder={tr("Search your courses…")}
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setPage(0)
            }}
          />
        </label>
        {can("COURSE_CREATE") && (
          <Button
            onClick={() => {
              setForm({ slug: "", title: "", summary: "" })
              setOpen(true)
            }}
          >
            <Plus size={16} /> {tr("Create course")}
          </Button>
        )}
      </div>
      <RemoteState loading={remote.loading} error={remote.error} retry={remote.reload} />
      {!remote.loading && remote.data && (
        <div className="sporg-course-grid">
          {remote.data.content.map((c) => (
            <Link className="sporg-course-card" to={`/organizer/courses/${c.id}`} key={c.id}>
              <div
                className="sporg-cover-placeholder"
                aria-label={tr("Course thumbnail not provided")}
              >
                <BookOpen size={30} />
              </div>
              <div>
                <h2>{c.title}</h2>
                <p>{c.summary}</p>
                <span className="sporg-tag">{tr("Open studio →")}</span>
              </div>
            </Link>
          ))}
        </div>
      )}
      {remote.data?.totalElements === 0 && (
        <section className="sporg-empty">
          <BookOpen size={36} />
          <h2>{tr("Your first course starts here")}</h2>
          <p>{tr("Create a draft, add lessons and resources, then publish when it is ready.")}</p>
          {can("COURSE_CREATE") && (
            <Button onClick={() => setOpen(true)}>{tr("Create course")}</Button>
          )}
        </section>
      )}
      {remote.data && (
        <Pagination {...remote.data} page={page} busy={remote.loading} onChange={setPage} />
      )}
      {open && (
        <WorkspaceDialog
          title={tr("Create course")}
          busy={action.busy}
          close={() => setOpen(false)}
        >
          <form
            className="sporg-form"
            onSubmit={(e) => {
              e.preventDefault()
              void action.run(async () => {
                const c = await courseApi.create(org, form)
                setOpen(false)
                navigate(`/organizer/courses/${c.courseId}`)
              }, tr("Course created."))
            }}
          >
            <Input
              label={tr("Course title")}
              required
              maxLength={180}
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
            />
            <Input
              label={tr("URL slug")}
              required
              pattern="[a-z0-9]+(?:-[a-z0-9]+)*"
              maxLength={100}
              value={form.slug}
              onChange={(e) => setForm({ ...form, slug: e.target.value })}
            />
            <label>
              {tr("Summary")}
              <textarea
                required
                maxLength={1000}
                value={form.summary}
                onChange={(e) => setForm({ ...form, summary: e.target.value })}
              />
            </label>
            <ActionNotice {...action} />
            <Button type="submit" disabled={action.busy}>
              {action.busy ? tr("Creating…") : tr("Create draft")}
            </Button>
          </form>
        </WorkspaceDialog>
      )}
    </OrganizerSurface>
  )
}
