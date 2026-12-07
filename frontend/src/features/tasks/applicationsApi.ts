import { jsonBody, request, writeRequest } from '../../api'
import type { PricingType, Task } from './tasksApi'
import type { ProfileResponse } from '../profile/profileApi'

export type TaskDetails = {
  task: Task
  isOwner: boolean
  canEdit: boolean
  applicationState: 'AVAILABLE' | 'PROFILE_REQUIRED' | 'SENT' | 'SELECTED' | 'NOT_SELECTED' | 'CLOSED' | null
}

export type ApplicationInput = {
  price: number
  durationDays: number
  terms: string
  pricingType: PricingType
}

export type TaskApplication = ApplicationInput & {
  id: number
  freelancerId: number
  profile: ProfileResponse
  selected: boolean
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
