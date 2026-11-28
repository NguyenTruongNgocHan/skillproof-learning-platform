import { useEffect, useState, type FormEvent } from "react"
import { Link, useNavigate } from "react-router-dom"
import { ArrowRight, BookOpen, Bot, Plus, Send, Sparkles, Trash2, X } from "lucide-react"
import { t as tr } from "@/locales/index"
import { useAuth } from "@/features/shared/auth/hooks/useAuth"
import { assistantApi, type AssistantConversation, type AssistantMessage, type AssistantSource } from "./assistantApi"
import { recommendationApi, type RecommendationItem } from "@/features/learner/discovery/api/recommendationApi"
import mascotLogo from "@/imports/logo_skillproof_dark.png"
import "./learner-assistant.css"

type DisplayMessage = Pick<AssistantMessage, "id" | "role" | "content" | "source_snapshot"> & {
  recommendations?: RecommendationItem[]
}
const shortcuts = [
  { label: "Khám phá khóa học", path: "/catalog", icon: BookOpen },
  { label: "Tiếp tục học", path: "/app/learning", icon: Sparkles },
  { label: "Luyện tập cộng đồng", path: "/app/community", icon: Bot },
]

function toDisplayMessage(message: AssistantMessage): DisplayMessage {
  return {
    id: message.id,
    role: message.role,
    content: message.content,
    source_snapshot: Array.isArray(message.source_snapshot) ? message.source_snapshot : [],
  }
}

function sourceHref(source: AssistantSource) {
  if (source.url?.startsWith("/")) return source.url
  if (source.id.startsWith("course:")) return `/catalog/${source.id.slice("course:".length)}`
  if (source.id.startsWith("library:")) return `/resources/${source.id.slice("library:".length)}`
  return "/catalog"
}

export default function LearnerAssistant() {
  const navigate = useNavigate()
  const { user } = useAuth()
  const [open, setOpen] = useState(false)
  const [draft, setDraft] = useState("")
  const [sending, setSending] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState("")
  const [conversations, setConversations] = useState<AssistantConversation[]>([])
  const [conversationId, setConversationId] = useState("")
  const [messages, setMessages] = useState<DisplayMessage[]>([])
  const [pathItems, setPathItems] = useState<RecommendationItem[]>([])

  useEffect(() => {
    if (!open) return
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false)
    }
    window.addEventListener("keydown", closeOnEscape)
    return () => window.removeEventListener("keydown", closeOnEscape)
  }, [open])

  useEffect(() => {
    if (!open || !user || conversationId) return
    let active = true
    setLoading(true)
    setError("")
    void (async () => {
      try {
        const rows = await assistantApi.conversations()
        if (!active) return
        const activeRows = rows.filter((item) => item.status === "ACTIVE")
        setConversations(rows)
        const firstConversation = activeRows[0]
        const selectedId = firstConversation
          ? firstConversation.id
          : (await assistantApi.create(tr("Cuộc trò chuyện mới"))).conversationId
        if (!active) return
        setConversationId(selectedId)
        setMessages((await assistantApi.messages(selectedId)).map(toDisplayMessage))
      } catch {
        if (active) setError(tr("Không thể tải lịch sử trợ lý. Hãy thử tải lại."))
      } finally {
        if (active) setLoading(false)
      }
    })()
    return () => { active = false }
  }, [open, user, conversationId])

  async function selectConversation(id: string) {
    if (!id || id === conversationId) return
    setLoading(true)
    setError("")
    setPathItems([])
    try {
      setMessages((await assistantApi.messages(id)).map(toDisplayMessage))
      setConversationId(id)
    } catch {
      setError(tr("Không thể mở cuộc trò chuyện này."))
    } finally {
      setLoading(false)
    }
  }

  async function startConversation() {
    if (!user || sending) return
    setLoading(true)
    setError("")
    setPathItems([])
    try {
      const created = await assistantApi.create(tr("Cuộc trò chuyện mới"))
      setConversations((current) => [{ id: created.conversationId, title: tr("Cuộc trò chuyện mới"), status: "ACTIVE", updated_at: new Date().toISOString(), last_message: null }, ...current])
      setConversationId(created.conversationId)
      setMessages([])
    } catch {
      setError(tr("Không thể tạo cuộc trò chuyện mới."))
    } finally {
      setLoading(false)
    }
  }

  async function archiveConversation() {
    if (!conversationId || sending) return
    setLoading(true)
    setError("")
    try {
      await assistantApi.archive(conversationId)
      setConversations((current) => current.filter((item) => item.id !== conversationId))
      setConversationId("")
      setMessages([])
    } catch {
      setError(tr("Không thể lưu trữ cuộc trò chuyện này."))
    } finally {
      setLoading(false)
    }
  }

  async function send(event?: FormEvent) {
    event?.preventDefault()
    const content = draft.trim()
    if (!content || sending || !user) return
    setDraft("")
    setError("")
    setSending(true)
    try {
      let activeId = conversationId
      if (!activeId) {
        activeId = (await assistantApi.create(content.slice(0, 100))).conversationId
        setConversationId(activeId)
      }
      const response = await assistantApi.send(activeId, content)
      const history = await assistantApi.messages(activeId)
      setMessages(history.map(toDisplayMessage))
      setConversations((rows) => {
        const next: AssistantConversation = { id: activeId, title: content.slice(0, 100), status: "ACTIVE", updated_at: new Date().toISOString(), last_message: response.answer }
        return [next, ...rows.filter((row) => row.id !== activeId)]
      })
      setPathItems([])
    } catch {
      setError(tr("Tin nhắn chưa gửi được. Nội dung vẫn nằm trong ô soạn để bạn thử lại."))
      setDraft(content)
    } finally {
      setSending(false)
    }
  }

  async function buildLearningPath() {
    const query = [...messages].reverse().find((item) => item.role === "USER")?.content
    if (!query) return
    setError("")
    setLoading(true)
    try {
      const result = await recommendationApi.get(query, 8)
      setPathItems(result.learningPath ?? [])
      if (!(result.learningPath?.length)) setError(tr("Chưa có khóa học phù hợp với mục tiêu này. Hãy thử nêu kỹ năng hoặc chủ đề cụ thể hơn."))
    } catch {
      setError(tr("Chưa thể tạo lộ trình học lúc này."))
    } finally {
      setLoading(false)
    }
  }

  return (
    <aside className="learner-assistant" aria-label={tr("SkillProof learner assistant")}>
      {open && <>
        <button className="learner-assistant__backdrop" type="button" aria-label={tr("Close")} onClick={() => setOpen(false)} />
        <section className="learner-assistant__panel" aria-label={tr("Assistant conversation")} role="dialog" aria-modal="true">
          <header className="learner-assistant__header">
            <span className="learner-assistant__avatar"><img src={mascotLogo} alt="" /></span>
            <span><strong>{tr("Trợ lý SkillProof")}</strong><small>{tr("Trả lời dựa trên tài liệu và tiến độ của bạn")}</small></span>
            {user && <>
              <select aria-label={tr("Lịch sử trò chuyện")} value={conversationId} onChange={(event) => void selectConversation(event.target.value)} disabled={loading || sending}>
                <option value="">{tr("Cuộc trò chuyện hiện tại")}</option>
                {conversations.filter((item) => item.status === "ACTIVE").map((item) => <option key={item.id} value={item.id}>{item.title || item.last_message || tr("Cuộc trò chuyện mới")}</option>)}
              </select>
              <button type="button" aria-label={tr("Cuộc trò chuyện mới")} onClick={() => void startConversation()} disabled={loading || sending}><Plus size={17} /></button>
              <button type="button" aria-label={tr("Lưu trữ cuộc trò chuyện")} onClick={() => void archiveConversation()} disabled={!conversationId || loading || sending}><Trash2 size={16} /></button>
            </>}
            <button type="button" aria-label={tr("Đóng trợ lý")} onClick={() => setOpen(false)}><X size={18} /></button>
          </header>
          {!user ? <div className="learner-assistant__signin"><p>{tr("Đăng nhập để trợ lý sử dụng tiến độ và mục tiêu học tập của riêng bạn.")}</p><Link to="/login" onClick={() => setOpen(false)}>{tr("Đăng nhập")}</Link></div> : <>
            <div className="learner-assistant__messages" aria-live="polite">
              {loading && messages.length === 0 && <p className="learner-assistant__status">{tr("Đang tải cuộc trò chuyện…")}</p>}
              {!loading && messages.length === 0 && <div className="learner-assistant__welcome"><strong>{tr("Bạn muốn đạt mục tiêu gì?")}</strong><p>{tr("Hỏi về khóa học, tiến độ, deadline hoặc cách luyện tập. Trợ lý chỉ dùng nội dung công khai và dữ liệu học tập của chính bạn.")}</p></div>}
              {messages.map((message) => <article key={message.id}>
                <p className={`learner-assistant__message learner-assistant__message--${message.role.toLowerCase()}`}>{message.content}</p>
                {message.role === "ASSISTANT" && message.source_snapshot.length > 0 && <div className="learner-assistant__sources"><small>{tr("Nguồn tham khảo")}</small>{message.source_snapshot.map((source) => <Link key={source.id} to={sourceHref(source)} onClick={() => setOpen(false)}>{source.title}<ArrowRight size={12} /></Link>)}</div>}
              </article>)}
              {pathItems.length > 0 && <section className="learner-assistant__path"><strong>{tr("Lộ trình học đề xuất")}</strong><small>{tr("Lộ trình là kết quả gợi ý; đăng ký khóa học vẫn do bạn quyết định.")}</small>{pathItems.map((item) => <Link key={`${item.target_type}-${item.course_version_id ?? item.library_resource_id}`} to={item.target_type === "COURSE" ? `/catalog/${item.course_id}` : `/resources/${item.library_resource_id}`} onClick={() => setOpen(false)}><b>{item.position}. {item.title}</b>{item.summary && <small>{item.summary}</small>}</Link>)}</section>}
              {error && <p className="learner-assistant__error" role="alert">{error}</p>}
            </div>
            {user && <div className="learner-assistant__shortcuts">{shortcuts.map(({ label, path, icon: Icon }) => <button key={path} type="button" onClick={() => { navigate(path); setOpen(false) }}><Icon size={15} />{tr(label)}<ArrowRight size={14} /></button>)}</div>}
            {messages.some((message) => message.role === "USER") && <button className="learner-assistant__path-action" type="button" onClick={() => void buildLearningPath()} disabled={loading || sending}><Sparkles size={15} />{tr("Tạo lộ trình khóa học từ mục tiêu này")}</button>}
            <form className="learner-assistant__composer" onSubmit={(event) => void send(event)}>
              <input value={draft} onChange={(event) => setDraft(event.target.value)} placeholder={tr("Hỏi về việc học của bạn...")} aria-label={tr("Nhắn cho trợ lý")} disabled={!user || sending} />
              <button type="submit" aria-label={tr("Gửi tin nhắn")} disabled={!draft.trim() || sending || !conversationId && loading}><Send size={17} /></button>
            </form>
          </>}
        </section>
      </>}
      {!open && <button type="button" className="learner-assistant__launcher" onClick={() => setOpen(true)} aria-expanded={open} aria-label={tr("Hỏi SkillProof")}><span className="learner-assistant__launcher-icon"><img src={mascotLogo} alt="" /></span><span>{tr("Hỏi SkillProof")}</span></button>}
    </aside>
  )
}
