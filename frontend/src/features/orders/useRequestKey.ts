import { useRef } from 'react'

export function useRequestKey() {
  const previous = useRef<{ content: string; key: string } | null>(null)
  return (payload: object) => {
    const content = JSON.stringify(payload)
    if (previous.current?.content !== content) previous.current = { content, key: crypto.randomUUID() }
    return previous.current.key
  }
}
