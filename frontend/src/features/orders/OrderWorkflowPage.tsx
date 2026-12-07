import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api'
import { roleNames } from '../account/accountApi'
import { OrderReviewPanel } from '../reviews/OrderReviewPanel'
import { reportLink } from '../reports/reportsApi'
import { taskStatusLabel } from '../tasks/tasksApi'
import { CancellationPanel } from './CancellationPanel'
import { ResultPanel } from './ResultPanel'
import { eventDate, getOrderWorkflow, orderError, orderEventLabels, type OrderWorkflow } from './ordersApi'

export function OrderWorkflowPage() {
  const { id } = useParams()
  return id ? <OrderWorkflowContent key={id} taskId={id} /> : null
}

function OrderWorkflowContent({ taskId }: { taskId: string }) {
  const [workflow, setWorkflow] = useState<OrderWorkflow>()
  const [loading, setLoading] = useState(true)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const activeLoad = useRef<AbortController | null>(null)
  const feedback = useRef<HTMLDivElement>(null)
  const running = useRef(false)

  const load = useCallback(() => {
    activeLoad.current?.abort()
    const controller = new AbortController()
    activeLoad.current = controller
    return getOrderWorkflow(taskId, controller.signal).then((current) => {
      if (!controller.signal.aborted) setWorkflow(current)
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(orderError(failure, 'Не удалось загрузить заказ.'))
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false)
    })
  }, [taskId])

  useEffect(() => {
    void load()
    return () => activeLoad.current?.abort()
  }, [load])

  useEffect(() => {
    if (error) feedback.current?.focus()
  }, [error])

  async function run(action: () => Promise<void>, success: string) {
    if (running.current) return false
    running.current = true
    setPending(true)
    setError('')
    setNotice('')
    try {
      await action()
      await load()
      setNotice(success)
      return true
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) await load()
      setError(orderError(failure, 'Не удалось выполнить действие. Проверьте соединение и повторите.'))
      return false
    } finally {
      running.current = false
      setPending(false)
    }
  }

  const blocked = workflow?.cancellations.some((item) => item.status === 'PENDING') ?? false
  const editing = pending || loading
  const archiveOnly = workflow?.myRole === 'FREELANCER' && !workflow.isCurrentParticipant
  return (
    <main className="workspace workspace-narrow order-page">
      {workflow?.taskStatus === 'DRAFT' ? <Link to={`/tasks/${taskId}/edit`}>К черновику</Link>
        : <Link to={`/tasks/${taskId}`}>К задаче</Link>}
      <header className="agreement-heading">
        <h1>Результат и история</h1>
        {workflow?.taskTitle && <p>{workflow.taskTitle}</p>}
      </header>
      <div className="agreement-toolbar">
        {workflow && <p className="field-note">{archiveOnly ? 'История вашего участия' : taskStatusLabel[workflow.taskStatus]}</p>}
        <button type="button" className="secondary" disabled={editing} onClick={() => {
          setError('')
          setNotice('')
          setLoading(true)
          void load()
        }}>{loading ? 'Обновляем…' : 'Обновить'}</button>
      </div>
      {error && <div ref={feedback} tabIndex={-1} role="alert" className="error-message order-feedback">{error}</div>}
      {notice && <p role="status" className="notice">{notice}</p>}
      {!workflow && loading && <p role="status">Загружаем заказ…</p>}
      {workflow && (
        <>
          {workflow.isCurrentParticipant && (
            <div className="form-actions">
              <Link to={`/tasks/${taskId}/terms`}>Условия заказа</Link>
              {workflow.conversationId !== null && <Link to={`/messages/${workflow.conversationId}`}>Открыть диалог</Link>}
              <Link to={reportLink('TASK', taskId)}>Подать обращение</Link>
            </div>
          )}
          {blocked && <p className="notice"><a href="#cancellation">Открыт запрос отмены</a>. Пока он открыт, сдача и приёмка недоступны.</p>}
          {workflow.isCurrentParticipant && workflow.acceptedTermsVersionId !== null && (
            <ResultPanel taskId={taskId} workflow={workflow} pending={editing} blocked={blocked} run={run} />
          )}
          {workflow.isCurrentParticipant && workflow.taskStatus === 'COMPLETED' && (
            <OrderReviewPanel taskId={taskId} workflow={workflow} pending={editing} run={run} />
          )}
          <CancellationPanel taskId={taskId} workflow={workflow} pending={editing} run={run} />
          <section className="order-section">
            <h2>История действий</h2>
            {workflow.history.length === 0 ? <p className="empty-state">Действий пока нет.</p> : (
              <ol className="order-history">
                {workflow.history.map((event) => (
                  <li key={event.id}>
                    <strong>{orderEventLabels[event.kind]}</strong>
                    <p className="field-note">{roleNames[event.actor]} · <time dateTime={event.createdAt}>{eventDate(event.createdAt)}</time></p>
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
