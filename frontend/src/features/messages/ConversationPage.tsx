import { useEffect, useLayoutEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { reportLink } from '../reports/reportsApi'
import {
  formatMessageDate, getConversation, loadMessages, messageError, sendMessage,
  type Conversation, type Message,
} from './messagesApi'

function mergeMessages(current: Message[], added: Message[]): Message[] {
  const messages = new Map(current.map((message) => [message.id, message]))
  for (const message of added) messages.set(message.id, message)
  return [...messages.values()].sort((a, b) => a.id - b.id)
}

export function ConversationPage() {
  const { id } = useParams()
  return id ? <ConversationContent key={id} id={id} /> : null
}

function ConversationContent({ id }: { id: string }) {
  const [conversation, setConversation] = useState<Conversation>()
  const [messages, setMessages] = useState<Message[]>([])
  const [ready, setReady] = useState(false)
  const [hasOlder, setHasOlder] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [loadError, setLoadError] = useState('')
  const [historyError, setHistoryError] = useState('')
  const [pollError, setPollError] = useState('')
  const [loadingOlder, setLoadingOlder] = useState(false)
  const [draft, setDraft] = useState('')
  const [sending, setSending] = useState(false)
  const [sendError, setSendError] = useState('')
  const transcript = useRef<HTMLDivElement>(null)
  const cursor = useRef(0)
  const scrollBottom = useRef(false)
  const anchor = useRef<{ id: number; top: number } | null>(null)
  const olderRequest = useRef<AbortController | null>(null)
  const sendRequest = useRef<AbortController | null>(null)
  const retry = useRef<{ key: string; body: string } | null>(null)
  const length = Array.from(draft.trim()).length

  useEffect(() => {
    const controller = new AbortController()
    Promise.all([getConversation(id, controller.signal), loadMessages(id, controller.signal)]).then(([detail, page]) => {
      if (controller.signal.aborted) return
      setConversation(detail)
      scrollBottom.current = true
      cursor.current = page.messages.at(-1)?.id ?? 0
      setMessages(page.messages)
      setHasOlder(page.hasMore)
      setReady(true)
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setLoadError(messageError(failure, 'Не удалось загрузить диалог.'))
    })
    return () => controller.abort()
  }, [id, attempt])

  useEffect(() => () => {
    olderRequest.current?.abort()
    sendRequest.current?.abort()
  }, [])

  useLayoutEffect(() => {
    const viewport = transcript.current
    if (!viewport) return
    if (scrollBottom.current) {
      viewport.scrollTop = viewport.scrollHeight
    } else if (anchor.current) {
      const row = viewport.querySelector(`[data-message-id="${anchor.current.id}"]`)
      if (row) viewport.scrollTop += row.getBoundingClientRect().top - anchor.current.top
    }
    scrollBottom.current = false
    anchor.current = null
  }, [messages])

  useEffect(() => {
    if (!ready) return
    let timer: number | undefined
    let active: AbortController | undefined

    function stop() {
      window.clearTimeout(timer)
      active?.abort()
      active = undefined
    }

    function schedule(delay = 5000) {
      window.clearTimeout(timer)
      if (!document.hidden) timer = window.setTimeout(poll, delay)
    }

    function poll() {
      if (document.hidden || active) return
      const controller = new AbortController()
      active = controller
      let delay = 5000
      loadMessages(id, controller.signal, `?after=${cursor.current}`).then((page) => {
        if (controller.signal.aborted) return
        setPollError('')
        if (page.messages.length === 0) return
        cursor.current = page.messages.at(-1)!.id
        const pane = transcript.current
        if (!anchor.current && pane && pane.scrollHeight - pane.scrollTop - pane.clientHeight < 48) {
          scrollBottom.current = true
        }
        setMessages((current) => mergeMessages(current, page.messages))
        if (page.hasMore) delay = 0
      }).catch((failure: unknown) => {
        if (!controller.signal.aborted) setPollError(messageError(failure, 'Не удалось обновить сообщения. Повторим автоматически.'))
      }).finally(() => {
        if (active !== controller) return
        active = undefined
        schedule(delay)
      })
    }

    function visibility() {
      stop()
      if (!document.hidden) poll()
    }

    schedule()
    document.addEventListener('visibilitychange', visibility)
    return () => {
      stop()
      document.removeEventListener('visibilitychange', visibility)
    }
  }, [id, ready])

  async function loadOlder() {
    const first = messages[0]
    if (!first || olderRequest.current) return
    const controller = new AbortController()
    olderRequest.current = controller
    setLoadingOlder(true)
    setHistoryError('')
    try {
      const page = await loadMessages(id, controller.signal, `?before=${first.id}`)
      if (controller.signal.aborted) return
      const pane = transcript.current
      if (pane) {
        const top = pane.getBoundingClientRect().top
        const visibleRow = Array.from(pane.querySelectorAll<HTMLElement>('[data-message-id]'))
          .find((row) => row.getBoundingClientRect().bottom > top)
        if (visibleRow) anchor.current = { id: Number(visibleRow.dataset.messageId), top: visibleRow.getBoundingClientRect().top }
      }
      setMessages((current) => mergeMessages(current, page.messages))
      setHasOlder(page.hasMore)
    } catch (failure) {
      if (!controller.signal.aborted) setHistoryError(messageError(failure, 'Не удалось загрузить предыдущие сообщения.'))
    } finally {
      olderRequest.current = null
      if (!controller.signal.aborted) setLoadingOlder(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (sendRequest.current || length < 1 || length > 5000) return
    const body = draft.trim()
    const previous = retry.current
    const key = previous?.body === body ? previous.key : crypto.randomUUID()
    retry.current = { key, body }
    const controller = new AbortController()
    sendRequest.current = controller
    setSending(true)
    setSendError('')
    try {
      const sent = await sendMessage(id, key, body, controller.signal)
      if (controller.signal.aborted) return
      scrollBottom.current = true
      setMessages((current) => mergeMessages(current, [sent]))
      setDraft('')
      retry.current = null
    } catch (failure) {
      if (!controller.signal.aborted) setSendError(messageError(failure, 'Не удалось отправить сообщение. Попробуйте ещё раз.'))
    } finally {
      sendRequest.current = null
      if (!controller.signal.aborted) setSending(false)
    }
  }

  return (
    <main className="workspace conversation-page">
      <Link to="/messages">Все диалоги</Link>
      {loadError && (
        <div>
          <p className="error-message" role="alert">{loadError}</p>
          <button type="button" className="secondary" onClick={() => {
            setLoadError('')
            setAttempt((current) => current + 1)
          }}>Повторить</button>
        </div>
      )}
      {!loadError && !ready && <p role="status">Загружаем диалог…</p>}
      {conversation && (
        <>
      <header className="conversation-heading">
            <h1>{conversation.otherName}</h1>
            <Link to={`/tasks/${conversation.taskId}`}>{conversation.taskTitle ?? 'К задаче'}</Link>
            <div className="form-actions report-links">
              <Link to={reportLink('CONVERSATION', id)}>Пожаловаться на диалог</Link>
              <Link to={reportLink('USER', conversation.otherUserId)}>Пожаловаться на собеседника</Link>
            </div>
          </header>
          {historyError && <p className="error-message" role="alert">{historyError}</p>}
          <div className="conversation-workspace">
          <section className="conversation-thread" aria-label="Переписка">
          <div className="conversation-transcript" ref={transcript} role="region" aria-label="История сообщений" tabIndex={0}>
            {hasOlder && (
              <button type="button" className="secondary conversation-older" disabled={loadingOlder}
                onClick={() => void loadOlder()}>{loadingOlder ? 'Загружаем…' : 'Загрузить предыдущие'}</button>
            )}
            {messages.length === 0 && <p className="empty-state">Сообщений пока нет. Напишите первое.</p>}
            <ol className="message-list" aria-live="polite" aria-relevant="additions">
              {messages.map((message) => (
                <li key={message.id} data-message-id={message.id} className={message.own ? 'message message-own' : 'message'}>
                  <div className="message-meta">
                    <strong>{message.own ? 'Вы' : conversation.otherName}</strong>
                    <time dateTime={message.createdAt}>{formatMessageDate(message.createdAt)}</time>
                  </div>
                  <p>{message.body}</p>
                  {!message.own && <Link className="message-report" aria-label="Пожаловаться на сообщение"
                    to={reportLink('MESSAGE', message.id)}>Пожаловаться</Link>}
                </li>
              ))}
            </ol>
          </div>
          {pollError && <p className="field-note" role="status">{pollError}</p>}
          <form className="field-layout conversation-compose" aria-busy={sending} onSubmit={(event) => void submit(event)}>
            <label htmlFor="message-body">Сообщение</label>
            <textarea id="message-body" rows={3} value={draft} readOnly={sending}
              aria-invalid={length > 5000} aria-describedby={length > 5000 ? 'message-limit' : undefined}
              onChange={(event) => { setDraft(event.target.value); setSendError('') }} />
            {length > 5000 && <p id="message-limit" className="error-message" role="alert">Сократите сообщение до 5000 символов.</p>}
            {sendError && <p className="error-message" role="alert">{sendError}</p>}
            <div className="form-actions">
              <button type="submit" disabled={sending || length < 1 || length > 5000}>
                {sending ? 'Отправляем…' : sendError ? 'Повторить отправку' : 'Отправить'}
              </button>
            </div>
          </form>
          </section>
          <aside className="conversation-context"><p className="eyebrow">ОБСУЖДЕНИЕ</p><h2>{conversation.taskTitle ?? 'Задача'}</h2><p>Переписка доступна только участникам задачи.</p><Link to={`/tasks/${conversation.taskId}`}>Открыть задачу ↗</Link></aside>
          </div>
        </>
      )}
    </main>
  )
}
