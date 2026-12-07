import { ApiError, jsonBody, request, writeRequest } from '../../api'
import type { AccountRole } from '../account/accountApi'
import type { OrderReview } from '../reviews/reviewsApi'

export const targetLabels = {
  TASK: 'Задача',
  CONVERSATION: 'Диалог',
  MESSAGE: 'Сообщение',
  REVIEW: 'Отзыв',
  USER: 'Пользователь',
}
export const categoryLabels = {
  ABUSE: 'Оскорбления или угрозы',
  SPAM: 'Спам',
  MISLEADING: 'Вводит в заблуждение',
  OTHER: 'Другое',
}
export const reportStatusLabels = {
  OPEN: 'Открыто',
  IN_REVIEW: 'На рассмотрении',
  CLOSED: 'Закрыто',
}
export const moderationLabels = {
  REPORT_UPDATED: 'Обращение обновлено',
  CONTEXT_VIEWED: 'Контекст переписки просмотрен',
  REVIEW_HIDDEN: 'Отзыв скрыт',
}

export type TargetType = keyof typeof targetLabels
export type ReportCategory = keyof typeof categoryLabels
export type ReportStatus = keyof typeof reportStatusLabels

export type Report = {
  id: number
  targetType: TargetType
  targetId: number
  category: ReportCategory
  description: string
  status: ReportStatus
  response: string | null
  createdAt: string
  updatedAt: string
}

export type ReportPage = { items: Report[]; nextBefore: number | null }
export type OperatorReport = {
  report: Report
  revision: number
  operatorNotes: string | null
  review: OrderReview | null
  task: { title: string | null; description: string | null } | null
  actions: { id: number; operatorId: number; kind: keyof typeof moderationLabels; detail: string | null; createdAt: string }[]
}
export type ContextMessage = { id: number; author: AccountRole; body: string; createdAt: string; reported: boolean }
export type ReportUpdate = { expectedRevision: number; status: ReportStatus; response: string; operatorNotes: string }

export function reportLink(type: TargetType, id: number | string): string {
  return `/reports/new?type=${type}&id=${id}`
}

export async function createReport(targetType: TargetType, targetId: number, category: ReportCategory, description: string): Promise<Report> {
  const response = await writeRequest('/api/reports', { method: 'POST', ...jsonBody({ targetType, targetId, category, description }) })
  return response.json() as Promise<Report>
}

export async function listReports(path: string, filters: URLSearchParams, signal: AbortSignal): Promise<ReportPage> {
  const response = await request(`${path}?${filters}`, { signal })
  return response.json() as Promise<ReportPage>
}

const operatorPath = (id: string) => `/api/operator/reports/${id}`

export async function getOperatorReport(id: string, signal: AbortSignal): Promise<OperatorReport> {
  return (await request(operatorPath(id), { signal })).json() as Promise<OperatorReport>
}

export async function updateReport(id: string, input: ReportUpdate): Promise<void> {
  await writeRequest(operatorPath(id), { method: 'PUT', ...jsonBody(input) })
}

export async function loadReportContext(id: string): Promise<ContextMessage[]> {
  const response = await writeRequest(`${operatorPath(id)}/context`, { method: 'POST' })
  return response.json() as Promise<ContextMessage[]>
}

export async function hideReportedReview(id: string, reason: string): Promise<void> {
  await writeRequest(`${operatorPath(id)}/hide-review`, { method: 'PUT', ...jsonBody({ reason }) })
}

export function reportError(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 403) return 'Действие недоступно для этого аккаунта.'
    if ([400, 404, 409, 429].includes(error.status) && error.detail) return error.detail
  }
  return fallback
}
