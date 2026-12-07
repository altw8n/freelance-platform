import { ApiError, jsonBody, request, writeRequest } from '../../api'

export type AccountRole = 'CUSTOMER' | 'FREELANCER'

export type Account = {
  id: number
  email: string
  role: AccountRole
  isOperator: boolean
}

export const roleNames: Record<AccountRole, string> = {
  CUSTOMER: 'Заказчик',
  FREELANCER: 'Исполнитель',
}

export async function getCurrentAccount(signal?: AbortSignal): Promise<Account | null> {
  try {
    const response = await request('/api/accounts/me', { signal })
    return await response.json() as Account
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

export async function signIn(email: string, password: string): Promise<Account> {
  await writeRequest('/api/accounts/login', {
    method: 'POST',
    body: new URLSearchParams({ email, password }),
  })
  const account = await getCurrentAccount()
  if (account === null) throw new ApiError(401)
  return account
}

export async function register(email: string, password: string, role: AccountRole): Promise<{ emailVerificationRequired: boolean }> {
  const response = await writeRequest('/api/accounts/register', {
    method: 'POST',
    ...jsonBody({ email, password, role }),
  })
  return response.json() as Promise<{ emailVerificationRequired: boolean }>
}

export async function signOut(): Promise<void> {
  await writeRequest('/api/accounts/logout', { method: 'POST' })
}

export type AccountLinkPurpose = 'verification' | 'password-reset'

export async function requestAccountLink(purpose: AccountLinkPurpose, email: string): Promise<void> {
  await writeRequest(`/api/accounts/${purpose}/request`, {
    method: 'POST',
    ...jsonBody({ email }),
  })
}

export async function confirmAccountLink(purpose: AccountLinkPurpose, token: string, password: string): Promise<void> {
  await writeRequest(`/api/accounts/${purpose}/confirm`, {
    method: 'POST',
    ...jsonBody({ token, password }),
  })
}
