import type { AccountRole } from './accountApi'

const localRoute = /^\/(?:tasks(?:\/(?:mine|new|[1-9]\d*(?:\/(?:edit|terms|result))?))?|freelancers\/[1-9]\d*|messages(?:\/[1-9]\d*)?|profile|applications\/mine|orders\/mine|reports\/(?:mine|new)|operator\/reports(?:\/[1-9]\d*)?)\/?$/

export function signInReturn(value: unknown, role?: AccountRole): string | undefined {
  if (typeof value !== 'string') return undefined
  const path = value.split(/[?#]/, 1)[0].replace(/\/$/, '')
  if (!localRoute.test(path)) return undefined
  if (role === 'FREELANCER' && /^\/tasks\/(?:mine|new|\d+\/edit)$/.test(path)) return undefined
  if (role === 'CUSTOMER' && ['/profile', '/applications/mine', '/orders/mine'].includes(path)) return undefined
  return value
}
