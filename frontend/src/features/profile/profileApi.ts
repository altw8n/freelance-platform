import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type ProfileFields = {
  firstName: string
  lastName: string
  middleName: string
  university: string
  githubUrl: string
  about: string
}

export type ProfileResponse = {
  firstName: string
  lastName: string
  middleName: string | null
  university: string | null
  githubUrl: string | null
  about: string | null
}

const profilePath = '/api/freelancer-profiles/me'

function formValues(profile?: ProfileResponse): ProfileFields {
  return {
    firstName: profile?.firstName ?? '',
    lastName: profile?.lastName ?? '',
    middleName: profile?.middleName ?? '',
    university: profile?.university ?? '',
    githubUrl: profile?.githubUrl ?? '',
    about: profile?.about ?? '',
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

export function profileErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 403) return 'Не удалось получить доступ к профилю. Попробуйте войти снова.'
    if (error.status === 400) return 'Проверьте имя, фамилию и ссылку на GitHub.'
  }
  return fallback
}
