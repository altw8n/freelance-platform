import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type Conversation = {
  id: number
  taskId: number
  taskTitle: string | null
  otherName: string
  otherUserId: number
  lastActivityAt: string
  lastMessage: string | null
}

export type Message = { id: number; own: boolean; body: string; createdAt: string }
export type MessagePage = { messages: Message[]; hasMore: boolean }

export async function listConversations(signal: AbortSignal): Promise<Conversation[]> {
  const response = await request('/api/conversations', { signal })
  return response.json() as Promise<Conversation[]>
}

export async function getConversation(id: string, signal: AbortSignal): Promise<Conversation> {
  const response = await request(`/api/conversations/${id}`, { signal })
  return response.json() as Promise<Conversation>
}

export async function loadMessages(id: string, signal: AbortSignal, cursor = ''): Promise<MessagePage> {
  const response = await request(`/api/conversations/${id}/messages${cursor}`, { signal })
  return response.json() as Promise<MessagePage>
}

export async function sendMessage(id: string, clientMessageId: string, body: string, signal: AbortSignal): Promise<Message> {
  const response = await writeRequest(`/api/conversations/${id}/messages`, {
    method: 'POST', ...jsonBody({ clientMessageId, body }), signal,
  })
  return response.json() as Promise<Message>
}

export async function openConversation(taskId: string, applicationId: number): Promise<number> {
  const response = await writeRequest(`/api/tasks/${taskId}/applications/${applicationId}/conversation`, { method: 'PUT' })
  const { id } = await response.json() as { id: number }
  return id
}

export function messageError(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 404) return 'Диалог недоступен.'
    if (error.detail && [400, 409, 429].includes(error.status)) return error.detail
  }
  return fallback
}

const dateTime = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium', timeStyle: 'short' })

export function formatMessageDate(value: string): string {
  return dateTime.format(new Date(value))
}
