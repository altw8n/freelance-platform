import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { formatMessageDate, listConversations, messageError, type Conversation } from './messagesApi'

export function ConversationListPage() {
  const [conversations, setConversations] = useState<Conversation[]>()
  const [problem, setProblem] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [pending, setPending] = useState(true)

  useEffect(() => {
    let request: AbortController | undefined
    function refresh() {
      if (request || document.hidden) return
      const controller = new AbortController()
      request = controller
      setPending(true)
      setProblem('')
      listConversations(controller.signal).then((value) => {
        if (!controller.signal.aborted) setConversations(value)
      }).catch((failure: unknown) => {
        if (!controller.signal.aborted) setProblem(messageError(failure, 'Не удалось загрузить диалоги.'))
      }).finally(() => {
        if (!controller.signal.aborted) setPending(false)
        if (request === controller) request = undefined
      })
    }

    refresh()
    document.addEventListener('visibilitychange', refresh)
    window.addEventListener('focus', refresh)
    return () => {
      request?.abort()
      document.removeEventListener('visibilitychange', refresh)
      window.removeEventListener('focus', refresh)
    }
  }, [attempt])

  return (
    <main className="workspace workspace-narrow">
      <div className="page-heading">
        <h1>Сообщения</h1>
        <button type="button" className="secondary" disabled={pending} onClick={() => setAttempt((current) => current + 1)}>
          {pending ? 'Обновляем…' : 'Обновить'}
        </button>
      </div>
      {pending && !conversations && <p role="status">Загружаем диалоги…</p>}
      {problem && <p className="error-message" role="alert">{problem}</p>}
      {conversations?.length === 0 && <p className="empty-state">Здесь появятся диалоги по откликам.</p>}
      {conversations && conversations.length > 0 && (
        <ul className="conversation-list">
          {conversations.map((conversation) => (
            <li key={conversation.id}>
              <Link className="conversation-row" to={`/messages/${conversation.id}`}>
                <strong>{conversation.otherName}</strong>
                <time dateTime={conversation.lastActivityAt}>{formatMessageDate(conversation.lastActivityAt)}</time>
                <span>{conversation.taskTitle ?? 'Задача'}</span>
                <p>{conversation.lastMessage ?? 'Сообщений пока нет.'}</p>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </main>
  )
}
