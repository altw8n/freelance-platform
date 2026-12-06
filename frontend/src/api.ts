export class ApiError extends Error {
  readonly status: number
  readonly detail: string | undefined

  constructor(status: number, detail?: string) {
    super(`HTTP ${status}`)
    this.status = status
    this.detail = detail
  }
}

export async function request(path: string, init?: RequestInit): Promise<Response> {
  const response = await fetch(path, init)
  if (!response.ok) {
    const body: unknown = await response.json().catch(() => null)
    const detail = typeof body === 'object' && body !== null && 'detail' in body
      && typeof body.detail === 'string' ? body.detail : undefined
    throw new ApiError(response.status, detail)
  }
  return response
}

export async function writeRequest(path: string, init: RequestInit): Promise<Response> {
  const csrf = await request('/api/accounts/csrf').then(
    (response) => response.json() as Promise<{ headerName: string; token: string }>,
  )
  const headers = new Headers(init.headers)
  headers.set(csrf.headerName, csrf.token)
  return request(path, { ...init, headers })
}

export function jsonBody(value: unknown): RequestInit {
  return {
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(value),
  }
}
