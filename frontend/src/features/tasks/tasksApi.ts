import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type TaskBudget =
  | { type: 'UNSPECIFIED' | 'OPEN_TO_OFFERS' }
  | { type: 'FIXED'; amount: number }

const rubles = new Intl.NumberFormat('ru-RU', {
  style: 'currency', currency: 'RUB', maximumFractionDigits: 0,
})

export function formatRubles(amount: number): string {
  return rubles.format(amount)
}

export function budgetLabel(budget?: TaskBudget): string | undefined {
  if (budget?.type === 'FIXED') return formatRubles(budget.amount)
  if (budget?.type === 'OPEN_TO_OFFERS') return 'Жду предложений по бюджету'
}

export type Task = {
  id: number
  title: string | null
  description: string | null
  status: 'DRAFT' | 'PUBLISHED'
  budget: TaskBudget
}

type DraftInput = { title: string; description: string; budget: TaskBudget }

export async function listTasks(mine: boolean, signal?: AbortSignal): Promise<Task[]> {
  const response = await request(mine ? '/api/tasks/mine' : '/api/tasks', { signal })
  return await response.json() as Task[]
}

export async function saveDraft(input: DraftInput, id?: number): Promise<Task> {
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
      if (error.detail?.includes('title and description')) return 'Для публикации заполните название и описание.'
      if (error.detail === 'A task budget is required') return 'Укажите бюджет или отметьте, что ждёте предложений.'
      return 'Состояние задачи изменилось. Откройте её заново из раздела «Мои задачи».'
    }
    if (error.status === 400) {
      if (error.detail === 'Invalid task budget') return 'Проверьте сумму бюджета. Укажите целое число рублей от 1 до 2 147 483 647.'
      return 'Укажите название или описание. Название — до 255 символов.'
    }
  }
  return 'Не удалось выполнить запрос. Попробуйте ещё раз.'
}
