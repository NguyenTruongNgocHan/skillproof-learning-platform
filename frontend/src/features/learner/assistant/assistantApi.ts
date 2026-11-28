import { apiClient } from "@/api/client/apiClient"

const e = encodeURIComponent

export interface AssistantConversation {
  id: string
  title: string | null
  status: "ACTIVE" | "ARCHIVED" | "DELETED"
  updated_at: string
  last_message: string | null
}

export interface AssistantMessage {
  id: string
  sequence_no: number
  role: "USER" | "ASSISTANT"
  content: string
  model_version: string | null
  source_snapshot: AssistantSource[]
  created_at: string
}

export interface AssistantSource {
  id: string
  title: string
  url?: string | null
  relevance?: number
}

export const assistantApi = {
  conversations: () => apiClient.get<AssistantConversation[]>("/me/assistant/conversations"),
  create: (title?: string) =>
    apiClient.post<{ conversationId: string }>("/me/assistant/conversations", { title }),
  messages: (conversationId: string) =>
    apiClient.get<AssistantMessage[]>(`/me/assistant/conversations/${e(conversationId)}/messages`),
  send: (conversationId: string, content: string) =>
    apiClient.post<{
      messageId: string
      answer: string
      model: string
      sources: AssistantSource[]
    }>(`/me/assistant/conversations/${e(conversationId)}/messages`, { content }, undefined, 120000),
  archive: (conversationId: string) =>
    apiClient.delete<void>(`/me/assistant/conversations/${e(conversationId)}`),
}
