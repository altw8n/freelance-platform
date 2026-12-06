import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type Task = {
  id: number
  title: string | null
  description: string | null
  status: 'DRAFT' | 'PUBLISHED'
}

type DraftText = { title: string; description: string }

export async function listTasks(mine: boolean, signal?: AbortSignal): Promise<Task[]> {
  const response = await request(mine ? '/api/tasks/mine' : '/api/tasks', { signal })
  return await response.json() as Task[]
}

export async function saveDraft(text: DraftText, id?: number): Promise<Task> {
  const response = await writeRequest(id === undefined ? '/api/tasks' : `/api/tasks/${id}`, {
    method: id === undefined ? 'POST' : 'PATCH',
    ...jsonBody(text),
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
      return 'Состояние задачи изменилось. Откройте её заново из раздела «Мои задачи».'
    }
    if (error.status === 400) return 'Укажите название или описание. Название — до 255 символов.'
  }
  return 'Не удалось выполнить запрос. Попробуйте ещё раз.'
}
