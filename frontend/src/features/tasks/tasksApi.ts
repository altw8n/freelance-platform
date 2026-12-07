import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type PricingType = 'FIXED' | 'HOURLY'
export type TaskBudget = {
  type: 'UNSPECIFIED' | 'OPEN_TO_OFFERS' | 'FIXED' | 'HOURLY_RANGE'
  pricingType: PricingType
  amount?: number | null
  hourlyMin?: number | null
  hourlyMax?: number | null
}

export const categoryLabels = {
  WEBSITES: 'Сайты',
  BOTS: 'Боты',
  AUTOMATION: 'Автоматизация',
} as const

export const experienceLabels = {
  ENTRY: 'Начинающий',
  INTERMEDIATE: 'Средний',
  EXPERT: 'Опытный',
} as const

export type TaskOptions = {
  category: keyof typeof categoryLabels | null
  experienceLevel: keyof typeof experienceLabels | null
  estimatedDays: number | null
}

export const pricingLabels: Record<PricingType, string> = {
  FIXED: 'Фиксированная цена',
  HOURLY: 'Почасовая ставка',
}

const rubles = new Intl.NumberFormat('ru-RU', {
  style: 'currency', currency: 'RUB', maximumFractionDigits: 0,
})

export function formatRubles(amount: number): string {
  return rubles.format(amount)
}

export function budgetLabel(budget?: TaskBudget): string | undefined {
  if (budget?.type === 'FIXED' && budget.amount != null) return `${formatRubles(budget.amount)} за работу`
  if (budget?.type === 'HOURLY_RANGE' && budget.hourlyMin != null && budget.hourlyMax != null) {
    return budget.hourlyMin === budget.hourlyMax
      ? `${formatRubles(budget.hourlyMax)}/час`
      : `${budget.hourlyMin.toLocaleString('ru-RU')}–${formatRubles(budget.hourlyMax)}/час`
  }
  if (budget?.type === 'OPEN_TO_OFFERS') {
    return budget.pricingType === 'HOURLY' ? 'Ставка обсуждается' : 'Бюджет обсуждается'
  }
}

export type TaskStatus = 'DRAFT' | 'OPEN' | 'AGREEMENT' | 'IN_PROGRESS' | 'REVIEW' | 'COMPLETED' | 'CANCELLED'

export const taskStatusLabel: Record<TaskStatus, string> = {
  DRAFT: 'Черновик',
  OPEN: 'Идёт поиск',
  AGREEMENT: 'Согласование',
  IN_PROGRESS: 'В работе',
  REVIEW: 'На проверке',
  COMPLETED: 'Завершена',
  CANCELLED: 'Отменена',
}

export type Task = TaskOptions & {
  id: number
  title: string | null
  description: string | null
  status: TaskStatus
  budget: TaskBudget
  publishedAt: string | null
  publicationVersion: number
  applicationCount: number
}

export type TaskInput = {
  title: string
  description: string
  budget: TaskBudget
  options: TaskOptions
  expectedVersion?: number
}

export async function listMyTasks(signal: AbortSignal): Promise<Task[]> {
  const response = await request('/api/tasks/mine', { signal })
  return await response.json() as Task[]
}

export type TaskFeed = { items: Task[]; nextCursor: string | null }

export async function listFeed(filters: string, signal: AbortSignal): Promise<TaskFeed> {
  const response = await request(`/api/tasks?${filters}`, { signal })
  return response.json() as Promise<TaskFeed>
}

export async function loadEditableTask(id: number, signal: AbortSignal): Promise<Task> {
  const response = await request(`/api/tasks/${id}/edit`, { signal })
  return response.json() as Promise<Task>
}

export async function saveDraft(input: TaskInput, id?: number): Promise<Task> {
  const response = await writeRequest(id === undefined ? '/api/tasks' : `/api/tasks/${id}`, {
    method: id === undefined ? 'POST' : 'PATCH',
    ...jsonBody(input),
  })
  return await response.json() as Task
}

export async function publishTask(id: number): Promise<void> {
  await writeRequest(`/api/tasks/${id}/publish`, { method: 'POST' })
}

export function taskErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Обновите страницу и войдите снова.'
    if (error.status === 403) return 'Не удалось подтвердить действие. Попробуйте ещё раз.'
    if (error.status === 404) return 'Задача недоступна.'
    if (error.status === 409) {
      if (error.detail && !error.detail.startsWith('Only drafts')) return error.detail
      return 'Состояние задачи изменилось. Откройте её заново из раздела «Мои задачи».'
    }
    if (error.status === 400) {
      return error.detail || 'Проверьте заполненные поля.'
    }
  }
  return 'Не удалось выполнить запрос. Попробуйте ещё раз.'
}
