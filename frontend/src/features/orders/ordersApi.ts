import { ApiError, jsonBody, request, writeRequest } from '../../api'
import type { AccountRole } from '../account/accountApi'
import type { TaskStatus } from '../tasks/tasksApi'
import type { OrderReview } from '../reviews/reviewsApi'

export type ReviewDecision = 'ACCEPTED' | 'CHANGES_REQUESTED'
export type CancellationAction = 'ACCEPT' | 'REJECT' | 'WITHDRAW'
type CancellationStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN'

export type Submission = {
  id: number
  termsVersionId: number
  termsVersionNumber: number
  description: string
  resultUrl: string | null
  createdAt: string
  review: { decision: ReviewDecision; reason: string | null; createdAt: string } | null
}

export type Cancellation = {
  id: number
  initiatedBy: AccountRole
  reason: string
  status: CancellationStatus
  createdAt: string
  decidedAt: string | null
}

export const orderEventLabels = {
  PUBLISHED: 'Задача опубликована',
  AGREEMENT_OPENED: 'Открыто согласование',
  TERMS_PROPOSED: 'Предложена новая версия условий',
  TERMS_CONFIRMED: 'Условия подтверждены',
  TERMS_REVOKED: 'Подтверждение условий отозвано',
  WORK_STARTED: 'Работа началась',
  TERMS_APPLIED: 'Новые условия вступили в силу',
  AGREEMENT_REFUSED: 'Отказ до начала работы',
  RESULT_SUBMITTED: 'Результат сдан',
  CHANGES_REQUESTED: 'Запрошены исправления',
  RESULT_ACCEPTED: 'Результат принят',
  TASK_CANCELLED: 'Задача отменена',
  CANCELLATION_REQUESTED: 'Запрошена отмена заказа',
  CANCELLATION_ACCEPTED: 'Стороны согласились отменить заказ',
  CANCELLATION_REJECTED: 'Запрос отмены отклонён',
  CANCELLATION_WITHDRAWN: 'Запрос отмены отозван',
  REVIEW_PUBLISHED: 'Оставлен отзыв о работе',
}

export type OrderWorkflow = {
  taskTitle: string | null
  taskStatus: TaskStatus
  myRole: AccountRole
  isCurrentParticipant: boolean
  conversationId: number | null
  acceptedTermsVersionId: number | null
  acceptedTermsVersionNumber: number | null
  hasPendingTerms: boolean
  submissions: Submission[]
  cancellations: Cancellation[]
  history: { id: number; kind: keyof typeof orderEventLabels; actor: AccountRole; createdAt: string }[]
  review: OrderReview | null
}

const path = (taskId: string) => `/api/tasks/${taskId}`

export async function getOrderWorkflow(taskId: string, signal: AbortSignal): Promise<OrderWorkflow> {
  const response = await request(`${path(taskId)}/workflow`, { signal })
  return response.json() as Promise<OrderWorkflow>
}

export async function submitResult(taskId: string, payload: {
  clientRequestId: string
  expectedTermsVersionId: number
  expectedPreviousSubmissionId: number | null
  description: string
  resultUrl: string | null
}): Promise<void> {
  await writeRequest(`${path(taskId)}/submissions`, { method: 'POST', ...jsonBody(payload) })
}

export async function reviewResult(taskId: string, submissionId: number, decision: ReviewDecision, reason: string | null): Promise<void> {
  await writeRequest(`${path(taskId)}/submissions/${submissionId}/review`, {
    method: 'PUT', ...jsonBody({ decision, reason }),
  })
}

export async function cancelUnstartedTask(taskId: string, expectedStatus: TaskStatus): Promise<void> {
  await writeRequest(`${path(taskId)}/cancellation`, { method: 'PUT', ...jsonBody({ expectedStatus }) })
}

export async function requestOrderCancellation(taskId: string, payload: {
  clientRequestId: string
  expectedStatus: TaskStatus
  expectedTermsVersionId: number
  expectedSubmissionId: number | null
  reason: string
}): Promise<void> {
  await writeRequest(`${path(taskId)}/cancellation-requests`, { method: 'POST', ...jsonBody(payload) })
}

export async function decideCancellation(taskId: string, requestId: number, action: CancellationAction): Promise<void> {
  await writeRequest(`${path(taskId)}/cancellation-requests/${requestId}/decision`, {
    method: 'PUT', ...jsonBody({ action }),
  })
}

export function orderError(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 404) return 'Заказ или действие недоступны.'
    if ([400, 403, 409].includes(error.status) && error.detail) return error.detail
  }
  return fallback
}

const calendar = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium', timeStyle: 'short' })
export const eventDate = (value: string) => calendar.format(new Date(value))
