import { useState, type FormEvent } from 'react'
import { roleNames } from '../account/accountApi'
import type { TaskStatus } from '../tasks/tasksApi'
import type { RunOrderAction } from './ResultPanel'
import {
  cancelUnstartedTask, decideCancellation, eventDate, requestOrderCancellation,
  type Cancellation, type CancellationAction, type OrderWorkflow,
} from './ordersApi'
import { useRequestKey } from './useRequestKey'

const cancellationNames = {
  PENDING: 'Ожидает решения',
  ACCEPTED: 'Отмена согласована',
  REJECTED: 'Отмена отклонена',
  WITHDRAWN: 'Запрос отозван',
}

export function CancellationPanel({ taskId, workflow, pending, run }: {
  taskId: string
  workflow: OrderWorkflow
  pending: boolean
  run: RunOrderAction
}) {
  const [early, setEarly] = useState<TaskStatus>()
  const [reason, setReason] = useState('')
  const [opening, setOpening] = useState(false)
  const [confirming, setConfirming] = useState<number>()
  const requestKey = useRequestKey()
  const active = workflow.cancellations.find((item) => item.status === 'PENDING')
  const history = workflow.cancellations.filter((item) => item.status !== 'PENDING')
  const canCancelTask = workflow.myRole === 'CUSTOMER' && ['DRAFT', 'OPEN'].includes(workflow.taskStatus)
  const canRequest = workflow.isCurrentParticipant && ['IN_PROGRESS', 'REVIEW'].includes(workflow.taskStatus)

  if (!canCancelTask && !canRequest && !active && history.length === 0) return null

  async function request(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending || active || !reason.trim() || workflow.acceptedTermsVersionId === null) return
    const content = {
      expectedStatus: workflow.taskStatus,
      expectedTermsVersionId: workflow.acceptedTermsVersionId,
      expectedSubmissionId: workflow.submissions[0]?.id ?? null,
      reason: reason.trim(),
    }
    const key = requestKey({ ...content, previousCancellationId: workflow.cancellations[0]?.id })
    if (await run(() => requestOrderCancellation(taskId, { ...content, clientRequestId: key }), 'Запрос отмены создан.')) {
      setReason('')
      setOpening(false)
    }
  }

  async function decide(item: Cancellation, action: CancellationAction) {
    const message = {
      ACCEPT: 'Заказ отменён по согласию сторон.',
      REJECT: 'Запрос отмены отклонён.',
      WITHDRAW: 'Запрос отмены отозван.',
    }
    if (await run(() => decideCancellation(taskId, item.id, action), message[action])) setConfirming(undefined)
  }

  return (
    <section className="order-section" id="cancellation">
      <h2>Отмена</h2>
      {canCancelTask && early !== workflow.taskStatus && (
        <button type="button" className="secondary" disabled={pending} onClick={() => setEarly(workflow.taskStatus)}>Отменить задачу</button>
      )}
      {canCancelTask && early === workflow.taskStatus && (
        <>
          <p>Задача будет отменена. Она останется в истории{workflow.taskStatus === 'OPEN' && ', а приём откликов завершится'}.</p>
          <div className="form-actions">
            <button type="button" disabled={pending} onClick={() => void run(
              () => cancelUnstartedTask(taskId, early), 'Задача отменена.',
            )}>Подтвердить отмену задачи</button>
            <button type="button" className="secondary" disabled={pending} onClick={() => setEarly(undefined)}>Назад</button>
          </div>
        </>
      )}
      {active ? (
        <>
          <CancellationRecord item={active} />
          <p>Пока запрос открыт, сдача, приёмка и изменение условий приостановлены. Переписка остаётся доступной.</p>
          {active.initiatedBy === workflow.myRole ? (
            <button type="button" className="secondary" disabled={pending} onClick={() => void decide(active, 'WITHDRAW')}>
              Отозвать запрос
            </button>
          ) : (
            <>
              {confirming === active.id && <p className="notice">После подтверждения заказ будет отменён. История сохранится. Расчёты стороны решают самостоятельно.</p>}
              <div className="form-actions">
                {confirming === active.id ? (
                  <>
                    <button type="button" disabled={pending} onClick={() => void decide(active, 'ACCEPT')}>Подтвердить взаимную отмену</button>
                    <button type="button" className="secondary" disabled={pending} onClick={() => setConfirming(undefined)}>Назад</button>
                  </>
                ) : (
                  <>
                    <button type="button" disabled={pending} onClick={() => setConfirming(active.id)}>Согласиться на отмену</button>
                    <button type="button" className="secondary" disabled={pending} onClick={() => void decide(active, 'REJECT')}>Отклонить запрос</button>
                  </>
                )}
              </div>
            </>
          )}
        </>
      ) : canRequest && (
        opening ? (
          <form className="field-layout editor-form order-editor" onSubmit={(event) => void request(event)}>
            <p>Заказ будет отменён только после согласия второй стороны.</p>
            <label htmlFor="cancellation-reason">Причина отмены</label>
            <textarea id="cancellation-reason" value={reason} rows={4} maxLength={3000} required
              readOnly={pending} onChange={(event) => setReason(event.target.value)} />
            <div className="form-actions">
              <button type="submit" disabled={pending || !reason.trim()}>Отправить запрос отмены</button>
              <button type="button" className="secondary" disabled={pending} onClick={() => setOpening(false)}>Назад</button>
            </div>
          </form>
        ) : <button type="button" className="secondary" disabled={pending} onClick={() => setOpening(true)}>Предложить отмену заказа</button>
      )}
      {history.length > 0 && (
        <details className="agreement-extra">
          <summary>История запросов отмены</summary>
          {history.map((item) => <CancellationRecord key={item.id} item={item} />)}
        </details>
      )}
    </section>
  )
}

function CancellationRecord({ item }: { item: Cancellation }) {
  return (
    <div className="order-record">
      <p><strong>{cancellationNames[item.status]}</strong></p>
      <p className="field-note">{roleNames[item.initiatedBy]} · {eventDate(item.createdAt)}</p>
      <p className="task-description">{item.reason}</p>
      {item.decidedAt && <p className="field-note">Решение принято {eventDate(item.decidedAt)}</p>}
    </div>
  )
}
