import { ApiError, jsonBody, request, writeRequest } from '../../api'
import type { AccountRole } from '../account/accountApi'
import type { PricingType, TaskStatus } from '../tasks/tasksApi'

export type Terms = {
  scope: string | null
  exclusions: string | null
  pricingType: PricingType
  price: number
  estimatedHours: number | null
  hourLimit: number | null
  durationDays: number | null
  acceptanceCriteria: string | null
  materials: string | null
  additionalExpenses: string | null
  revisionPolicy: string | null
}

export const extraTerms = [
  { key: 'exclusions', label: 'Что не входит в работу' },
  { key: 'materials', label: 'Материалы и зависимости' },
  { key: 'additionalExpenses', label: 'Дополнительные расходы' },
  { key: 'revisionPolicy', label: 'Порядок исправлений' },
] as const

export type TermsVersion = {
  id: number
  number: number
  author: AccountRole
  createdAt: string
  terms: Terms
  customerAcceptedAt: string | null
  freelancerAcceptedAt: string | null
}

type Attempt = { id: number; freelancerName: string; createdAt: string; archivedAt: string | null }
export type AgreementList = { taskTitle: string | null; attempts: Attempt[] }
export type Agreement = {
  attempt: Attempt
  taskStatus: TaskStatus
  myRole: AccountRole
  versions: TermsVersion[]
  acceptedVersionId: number | null
  startedAt: string | null
  dueAt: string | null
  archivedBy: AccountRole | null
  archiveReason: string | null
  cancellationPending: boolean
}

const path = (taskId: string) => `/api/tasks/${taskId}/agreements`

export async function listAgreements(taskId: string, signal: AbortSignal): Promise<AgreementList> {
  const response = await request(path(taskId), { signal })
  return response.json() as Promise<AgreementList>
}

export async function getAgreement(taskId: string, id: number, signal: AbortSignal): Promise<Agreement> {
  const response = await request(`${path(taskId)}/${id}`, { signal })
  return response.json() as Promise<Agreement>
}

export async function proposeTerms(taskId: string, id: number, expectedVersionId: number, terms: Terms): Promise<void> {
  await writeRequest(`${path(taskId)}/${id}/versions`, { method: 'POST', ...jsonBody({ ...terms, expectedVersionId }) })
}

export async function setAcceptance(taskId: string, id: number, versionId: number, accept: boolean): Promise<void> {
  await writeRequest(`${path(taskId)}/${id}/versions/${versionId}/acceptance`, { method: accept ? 'PUT' : 'DELETE' })
}

export async function refuseAgreement(taskId: string, id: number, expectedVersionId: number, reason: string): Promise<void> {
  await writeRequest(`${path(taskId)}/${id}/refusal`, { method: 'POST', ...jsonBody({ expectedVersionId, reason }) })
}

export function agreementError(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 404) return 'Условия недоступны.'
    if ((error.status === 409 || error.status === 400) && error.detail) return error.detail
  }
  return fallback
}
