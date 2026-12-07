import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api'
import { roleNames } from '../account/accountApi'
import { eventDate } from '../orders/ordersApi'
import {
  categoryLabels, getOperatorReport, hideReportedReview, loadReportContext, moderationLabels, reportError,
  reportStatusLabels, targetLabels, updateReport, type ContextMessage, type OperatorReport, type ReportStatus, type ReportUpdate,
} from './reportsApi'

export function OperatorReportPage() {
  const { id } = useParams()
  return id ? <OperatorReportContent id={id} key={id} /> : null
}

function OperatorReportContent({ id }: { id: string }) {
  const [data, setData] = useState<OperatorReport>()
  const [draft, setDraft] = useState<ReportUpdate>()
  const [context, setContext] = useState<ContextMessage[]>()
  const [hide, setHide] = useState(false)
  const [reason, setReason] = useState('')
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const loadRequest = useRef<AbortController | null>(null)
  const running = useRef(false)

  const load = useCallback((reset: boolean) => {
    loadRequest.current?.abort()
    const controller = new AbortController()
    loadRequest.current = controller
    return getOperatorReport(id, controller.signal).then((value) => {
      if (controller.signal.aborted) return
      setData(value)
      if (reset) setDraft(toDraft(value))
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(reportError(failure, 'Не удалось загрузить обращение.'))
    })
  }, [id])

  useEffect(() => {
    void load(true)
    return () => loadRequest.current?.abort()
  }, [load])

  async function act(action: () => Promise<void>, success: string, reset = false) {
    if (running.current) return
    running.current = true
    setPending(true)
    setError('')
    setNotice('')
    try {
      await action()
      await load(reset)
      setNotice(success)
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) await load(false)
      setError(reportError(failure, 'Не удалось выполнить действие. Попробуйте ещё раз.'))
    } finally {
      running.current = false
      setPending(false)
    }
  }

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (draft && draft.expectedRevision === data?.revision) void act(() => updateReport(id, draft), 'Обращение обновлено.', true)
  }

  const chatTarget = data?.report.targetType === 'MESSAGE' || data?.report.targetType === 'CONVERSATION'
  return (
    <main className="workspace workspace-narrow">
      <Link to="/operator/reports">Все обращения</Link>
      <header className="agreement-heading"><h1>Обращение № {id}</h1></header>
      {error && <p className="error-message" role="alert">{error}</p>}
      {notice && <p className="notice" role="status">{notice}</p>}
      {!data && (error ? <button type="button" className="secondary" onClick={() => void load(true)}>Повторить</button> : <p role="status">Загружаем обращение…</p>)}
      {data && draft && (
        <>
          <p className="field-note">{targetLabels[data.report.targetType]}
            {data.report.targetType === 'USER' && ` № ${data.report.targetId}`} · {categoryLabels[data.report.category]} · {eventDate(data.report.createdAt)}</p>
          <p className="task-description">{data.report.description}</p>
          {data.task && (
            <section className="order-section">
              <h2>{data.task.title ?? 'Задача без названия'}</h2>
              {data.task.description && <p className="task-description">{data.task.description}</p>}
            </section>
          )}
          {chatTarget && (
            <section className="order-section">
              <h2>Контекст переписки</h2>
              <p className="field-note">Доступен фрагмент, связанный с обращением. Просмотр записывается в журнал.</p>
              {context === undefined ? (
                <button type="button" className="secondary" disabled={pending} onClick={() => void act(async () => {
                  setContext(await loadReportContext(id))
                }, 'Просмотр записан в журнал.')}>Показать контекст</button>
              ) : context.length === 0 ? <p>В момент обращения сообщений не было.</p> : (
                <ul className="order-history">
                  {context.map((item) => (
                    <li key={item.id}>
                      <strong>{roleNames[item.author]}{item.reported ? ' · Сообщение из жалобы' : ''}</strong>
                      <p className="field-note">{eventDate(item.createdAt)}</p>
                      <p className="task-description">{item.body}</p>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          )}
          {data.review && (
            <section className="order-section">
              <h2>Отзыв</h2>
              <p><strong>{data.review.review.rating} из 5</strong> · {data.review.visible ? 'Виден в профиле' : 'Скрыт'}</p>
              <p className="task-description">{data.review.review.comment}</p>
              {data.review.visible && (hide ? (
                <form className="field-layout editor-form" onSubmit={(event) => {
                  event.preventDefault()
                  if (reason.trim()) void act(() => hideReportedReview(id, reason.trim()), 'Отзыв скрыт.')
                }}>
                  <label htmlFor="hide-reason">Причина скрытия</label>
                  <textarea id="hide-reason" value={reason} maxLength={3000} rows={4} required
                    readOnly={pending} onChange={(event) => setReason(event.target.value)} />
                  <div className="form-actions">
                    <button type="submit" disabled={pending || !reason.trim()}>Подтвердить скрытие</button>
                    <button type="button" className="secondary" disabled={pending} onClick={() => setHide(false)}>Назад</button>
                  </div>
                </form>
              ) : <button type="button" className="secondary" disabled={pending} onClick={() => setHide(true)}>Скрыть отзыв</button>)}
            </section>
          )}
          <section className="order-section">
            <h2>Решение по обращению</h2>
            <form className="field-layout editor-form" onSubmit={save} aria-busy={pending}>
              {draft.expectedRevision !== data.revision && (
                <div className="notice">
                  <p>Текущий статус — {reportStatusLabels[data.report.status]}. Другой оператор обновил обращение.</p>
                  <button type="button" className="secondary" onClick={() => { setDraft(toDraft(data)); setError('') }}>
                    Загрузить сохранённое решение
                  </button>
                </div>
              )}
              <label htmlFor="case-status">Статус обращения</label>
              <select id="case-status" value={draft.status} disabled={pending}
                onChange={(event) => setDraft({ ...draft, status: event.target.value as ReportStatus })}>
                {Object.entries(reportStatusLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
              </select>
              <label htmlFor="case-answer">Ответ заявителю</label>
              <textarea id="case-answer" value={draft.response} maxLength={3000} rows={4} readOnly={pending}
                onChange={(event) => setDraft({ ...draft, response: event.target.value })} />
              <label htmlFor="case-notes">Внутренняя заметка</label>
              <textarea id="case-notes" value={draft.operatorNotes} maxLength={3000} rows={3} readOnly={pending}
                onChange={(event) => setDraft({ ...draft, operatorNotes: event.target.value })} />
              <p className="field-note">Заметка доступна только оператору.</p>
              <div className="form-actions"><button type="submit" disabled={pending || draft.expectedRevision !== data.revision}>Сохранить решение</button></div>
            </form>
          </section>
          <section className="order-section">
            <h2>Журнал действий</h2>
            {data.actions.length === 0 ? <p className="empty-state">Действий пока нет.</p> : (
              <ol className="order-history">
                {data.actions.map((action) => (
                  <li key={action.id}>
                    <strong>{moderationLabels[action.kind]}</strong>
                    <p className="field-note">Оператор № {action.operatorId} · {eventDate(action.createdAt)}</p>
                    {action.detail && <p className="task-description">{action.kind === 'REPORT_UPDATED'
                      ? action.detail.split(' → ').map((status) => reportStatusLabels[status as ReportStatus] ?? status).join(' → ')
                      : action.detail}</p>}
                  </li>
                ))}
              </ol>
            )}
          </section>
        </>
      )}
    </main>
  )
}

function toDraft(data: OperatorReport): ReportUpdate {
  return { expectedRevision: data.revision, status: data.report.status, response: data.report.response ?? '', operatorNotes: data.operatorNotes ?? '' }
}
