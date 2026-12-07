import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type ProfileFields = {
  firstName: string
  lastName: string
  middleName: string
  university: string
  githubUrl: string
  about: string
  specialization: string
  skills: string[]
}

export type ProfileResponse = {
  firstName: string
  lastName: string
  middleName: string | null
  university: string | null
  githubUrl: string | null
  about: string | null
  specialization: string | null
  skills: string[]
}

const profilePath = '/api/freelancer-profiles/me'

export type ProjectType = 'STUDY' | 'PERSONAL' | 'EXTERNAL'

export type ProjectInput = {
  title: string
  type: ProjectType
  description: string
  contribution: string
  projectUrl: string
}

export type PortfolioProject = Omit<ProjectInput, 'projectUrl'> & {
  id: number
  projectUrl: string | null
  createdAt: string
  updatedAt: string
}

export type PublicProfile = { profile: ProfileResponse; projects: PortfolioProject[] }

function formValues(profile?: ProfileResponse): ProfileFields {
  return {
    firstName: profile?.firstName ?? '',
    lastName: profile?.lastName ?? '',
    middleName: profile?.middleName ?? '',
    university: profile?.university ?? '',
    githubUrl: profile?.githubUrl ?? '',
    about: profile?.about ?? '',
    specialization: profile?.specialization ?? '',
    skills: profile?.skills ?? [],
  }
}

export async function loadProfile(signal: AbortSignal): Promise<ProfileFields> {
  try {
    const response = await request(profilePath, { signal })
    return formValues(await response.json() as ProfileResponse)
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return formValues()
    throw error
  }
}

export async function saveProfile(fields: ProfileFields): Promise<ProfileFields> {
  const response = await writeRequest(profilePath, { method: 'PUT', ...jsonBody(fields) })
  return formValues(await response.json() as ProfileResponse)
}

export async function loadPublicProfile(id: string, signal: AbortSignal): Promise<PublicProfile> {
  const response = await request(`/api/freelancer-profiles/${id}`, { signal })
  return response.json() as Promise<PublicProfile>
}

export async function loadProjects(signal: AbortSignal): Promise<PortfolioProject[]> {
  const response = await request(`${profilePath}/projects`, { signal })
  return response.json() as Promise<PortfolioProject[]>
}

export async function saveProject(fields: ProjectInput, id?: number): Promise<PortfolioProject> {
  const path = id === undefined ? `${profilePath}/projects` : `${profilePath}/projects/${id}`
  const response = await writeRequest(path, { method: id === undefined ? 'POST' : 'PUT', ...jsonBody(fields) })
  return response.json() as Promise<PortfolioProject>
}

export async function deleteProject(id: number): Promise<void> {
  await writeRequest(`${profilePath}/projects/${id}`, { method: 'DELETE' })
}

export function profileErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 403) return 'Не удалось получить доступ к профилю. Попробуйте войти снова.'
    if (error.status === 404) return error.detail || 'Профиль или проект недоступен.'
    if (error.status === 400 && error.detail) return error.detail
  }
  return fallback
}
