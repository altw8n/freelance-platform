import { ApiError, jsonBody, request, writeRequest } from '../../api'
import { formatRubles, type PricingType, type Task, type TaskStatus } from './tasksApi'
import type { ProfileResponse } from '../profile/profileApi'

export type TaskDetails = {
  task: Task
  isOwner: boolean
  canEdit: boolean
  conversationId: number | null
  hasAgreement: boolean
  applicationState: 'AVAILABLE' | 'PROFILE_REQUIRED' | ApplicationState | null
}

export type ApplicationState = 'SENT' | 'SELECTED' | 'NOT_SELECTED' | 'WITHDRAWN' | 'DECLINED' | 'CLOSED'

export const applicationStateLabel: Record<ApplicationState, string> = {
  SENT: 'Отправлен',
  SELECTED: 'Исполнитель выбран',
  NOT_SELECTED: 'Выбран другой исполнитель',
  WITHDRAWN: 'Отозван исполнителем',
  DECLINED: 'Отклонён заказчиком',
  CLOSED: 'Задача закрыта',
}

export type ApplicationInput = {
  price: number
  durationDays: number | null
  terms: string
  pricingType: PricingType
}

export type TaskApplication = ApplicationInput & {
  id: number
  freelancerId: number
  profile: ProfileResponse
  selected: boolean
  conversationId: number | null
  createdAt: string | null
  state: ApplicationState
}

export type MyApplication = ApplicationInput & {
  id: number
  taskId: number
  taskTitle: string | null
  taskStatus: TaskStatus
  createdAt: string | null
  state: ApplicationState
  canWithdraw: boolean
  conversationId: number | null
}

const applicationDate = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium' })

export function proposalPrice({ price, pricingType }: ApplicationInput): string {
  return `${formatRubles(price)}${pricingType === 'HOURLY' ? '/час' : ' за работу'}`
}

export function proposalDuration(days: number | null): string {
  return days === null ? 'Срок обсуждается' : `Срок: ${days} дн.`
}

export function proposalDate(date: string | null): string {
  return date ? applicationDate.format(new Date(date)) : 'Дата отклика не сохранена'
}

export async function getTaskDetails(id: string, signal: AbortSignal): Promise<TaskDetails> {
  const response = await request(`/api/tasks/${id}`, { signal })
  return response.json() as Promise<TaskDetails>
}

export async function listApplications(id: string, signal: AbortSignal): Promise<TaskApplication[]> {
  const response = await request(`/api/tasks/${id}/applications`, { signal })
  return response.json() as Promise<TaskApplication[]>
}

export async function sendApplication(id: string, input: ApplicationInput & { expectedTaskVersion: number }): Promise<void> {
  await writeRequest(`/api/tasks/${id}/applications`, {
    method: 'POST',
    ...jsonBody(input),
  })
}

export async function selectApplication(taskId: string, applicationId: number): Promise<void> {
  await writeRequest(`/api/tasks/${taskId}/applications/${applicationId}/selection`, { method: 'PUT' })
}

export async function listMyApplications(orders: boolean, signal: AbortSignal): Promise<MyApplication[]> {
  const response = await request(orders ? '/api/orders/mine' : '/api/applications/mine', { signal })
  return response.json() as Promise<MyApplication[]>
}

export async function withdrawApplication(taskId: number, applicationId: number): Promise<void> {
  await writeRequest(`/api/tasks/${taskId}/applications/${applicationId}/withdrawal`, { method: 'PUT' })
}

export function applicationErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 403) return 'Действие недоступно для этого аккаунта.'
    if (error.status === 404) return 'Задача или отклик недоступны.'
    if ((error.status === 409 || error.status === 400) && error.detail) return error.detail
  }
  return fallback
}
